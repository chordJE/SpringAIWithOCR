package com.example.demo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class OpenAIService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final String pythonCommand;

    @Value("${openai.api.key:}")
    private String apiKey;

    @Value("${openai.model:gpt-3.5-turbo}")
    private String model;
    
    @Value("${openai.image-model:gpt-4o-mini}")
    private String imageModel;

    public OpenAIService() {
        this.webClient = WebClient.builder()
                .baseUrl("https://api.openai.com/v1")
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.objectMapper = new ObjectMapper();
        this.pythonCommand = detectPythonCommand();
    }

    private String guessMimeType(String filename) {
        if (filename == null) return "image/png";
        String lower = filename.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        return "image/png";
    }

    public String translateImage(byte[] imageBytes, String filename, String targetLang) {
        if (apiKey == null || apiKey.isEmpty()) {
            throw new RuntimeException("OpenAI API 키가 설정되지 않았습니다. application.properties에 openai.api.key를 설정해주세요.");
        }

        try {
            String mimeType = guessMimeType(filename);
            String base64 = Base64.getEncoder().encodeToString(imageBytes);
            String dataUrl = "data:" + mimeType + ";base64," + base64;

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", imageModel);

            Map<String, Object> textPart = new HashMap<>();
            textPart.put("type", "text");
            textPart.put("text", "Translate the text in this image to " + targetLang + ". Return only the translated text.");

            Map<String, Object> imagePart = new HashMap<>();
            imagePart.put("type", "image_url");
            imagePart.put("image_url", Map.of("url", dataUrl));

            List<Map<String, Object>> content = List.of(textPart, imagePart);
            List<Map<String, Object>> messages = List.of(
                    Map.of("role", "user", "content", content)
            );

            requestBody.put("messages", messages);
            requestBody.put("temperature", 0.2);
            requestBody.put("max_tokens", 300);

            String response = webClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .body(BodyInserters.fromValue(requestBody))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(45))
                    .block();

            JsonNode jsonNode = objectMapper.readTree(response);
            String translated = jsonNode.path("choices")
                    .get(0)
                    .path("message")
                    .path("content")
                    .asText();

            return translated != null && !translated.isEmpty() ? translated : "번역 결과를 얻지 못했습니다.";
        } catch (Exception e) {
            throw new RuntimeException("OpenAI 이미지 번역 호출 중 오류가 발생했습니다: " + e.getMessage(), e);
        }
    }

    public String translateImageBase64(String base64Image, String targetLang) {
        String base64Data = base64Image;
        if (base64Image.contains(",")) {
            base64Data = base64Image.substring(base64Image.indexOf(",") + 1);
        }

        byte[] imageBytes = Base64.getDecoder().decode(base64Data);
        String extMime = "image/png";
        if (base64Image.startsWith("data:image/jpeg") || base64Image.startsWith("data:image/jpg")) {
            extMime = "image/jpeg";
        } else if (base64Image.startsWith("data:image/png")) {
            extMime = "image/png";
        } else if (base64Image.startsWith("data:image/gif")) {
            extMime = "image/gif";
        }

        // 임시 filename 추정
        String filename = extMime.contains("jpeg") ? "image.jpg" :
                extMime.contains("png") ? "image.png" :
                        "image.gif";

        return translateImage(imageBytes, filename, targetLang);
    }

    /**
     * Python 실행 명령어 자동 감지
     * 1. 가상환경이 있으면 가상환경의 Python 사용
     * 2. 없으면 시스템 Python 사용
     */
    private String detectPythonCommand() {
        File scriptDir = new File("../python-preprocessing");
        String os = System.getProperty("os.name").toLowerCase();
        
        // 가상환경 경로 확인
        File venvPython;
        if (os.contains("win")) {
            // Windows: venv\Scripts\python.exe 또는 venv\Scripts\python.bat
            venvPython = new File(scriptDir, "venv/Scripts/python.exe");
            if (!venvPython.exists()) {
                venvPython = new File(scriptDir, "venv/Scripts/python.bat");
            }
        } else {
            // Linux/Mac: venv/bin/python
            venvPython = new File(scriptDir, "venv/bin/python");
        }
        
        if (venvPython.exists()) {
            System.out.println("[PY] 가상환경 Python 발견: " + venvPython.getAbsolutePath());
            return venvPython.getAbsolutePath();
        } else {
            System.out.println("[PY] 가상환경이 없습니다. 시스템 Python을 사용합니다.");
            // 시스템 Python 사용 (python3 우선, 없으면 python)
            return "python";
        }
    }

        /**
     * Python 전처리 스크립트 호출
     * - preprocess.py 에게 content를 넘기고
     * - JSON 결과에서 cleaned_text 를 꺼내서 반환
     */
    private String preprocessWithPython(String content) {
    try {
        System.out.println("====== [PY] 전처리 시작 ======");
        System.out.println("[PY] 입력 content: " + content);

        // 현재 작업 디렉터리 확인용 로그
        System.out.println("[PY] 현재 작업 디렉터리 = " + Paths.get("").toAbsolutePath());

        // 1) python + preprocess.py + content 로 프로세스 실행
        ProcessBuilder pb = new ProcessBuilder(
                pythonCommand, "preprocess.py", content
        );

        // 2) backend 기준으로 ../python-preprocessing 폴더로 이동
        //    (backend 와 python-preprocessing 이 같은 선상에 있으니까)
        pb.directory(new File("../python-preprocessing"));

        System.out.println("[PY] 실행 디렉터리: " + pb.directory().getAbsolutePath());
        System.out.println("[PY] 디렉터리 존재 여부: " 
                + pb.directory().getAbsolutePath() + " -> " + pb.directory().exists());
        System.out.println("[PY] 명령어: " + String.join(" ", pb.command()));

        // stderr 도 stdout 으로 합치기 (에러 메시지도 같이 받기)
        pb.redirectErrorStream(true);

        Process process = pb.start();

        // 3) Python stdout 읽기 (UTF-8)
        byte[] bytes = process.getInputStream().readAllBytes();
        int exitCode = process.waitFor();

        String output = new String(bytes, StandardCharsets.UTF_8);

        System.out.println("[PY] 프로세스 종료 코드(exitCode): " + exitCode);
        System.out.println("[PY] raw output (stdout+stderr):");
        System.out.println(output);

        if (exitCode != 0) {
            System.out.println("[PY] 전처리 실패. 예외를 발생시킵니다.");
            throw new RuntimeException("Python 전처리 실패 (exitCode=" + exitCode + "): " + output);
        }

        // 4) JSON 파싱
        JsonNode root = objectMapper.readTree(output);

        String cleanedText = root.path("cleaned_text").asText();
        System.out.println("[PY] 파싱된 cleaned_text: " + cleanedText);

        System.out.println("====== [PY] 전처리 종료 ======");

        // cleaned_text 가 비어 있으면 원본 content 로 fallback
        return (cleanedText != null && !cleanedText.isEmpty()) ? cleanedText : content;

    } catch (Exception e) {
        System.out.println("[PY] 전처리 중 예외 발생: " + e.getMessage());
        e.printStackTrace();
        throw new RuntimeException("Python 전처리 호출 중 오류가 발생했습니다: " + e.getMessage(), e);
    }
}


    public String generateReply(String comment) {
        if (apiKey == null || apiKey.isEmpty()) {
            throw new RuntimeException("OpenAI API 키가 설정되지 않았습니다. application.properties에 openai.api.key를 설정해주세요.");
        }

        try {
            //  1) 먼저 Python 전처리 수행
            String preprocessedComment = preprocessWithPython(comment);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", model);

            //  2) OpenAI 에는 전처리된 텍스트를 기반으로 보냄
            List<Map<String, String>> messages = List.of(
                    Map.of("role", "system",
                           "content", "당신은 친절하고 전문적인 고객 서비스 담당자입니다. 사용자의 댓글에 대해 도움이 되는 답변을 한국어로 작성합니다."),
                    Map.of("role", "user",
                           "content",
                                   "다음 댓글에 대해 친절하고 도움이 되는 답변을 한국어로 작성해주세요.\n\n"
                                           + "원본 댓글:\n" + comment + "\n\n"
                                           + "전처리된 댓글:\n" + preprocessedComment)
            );

            requestBody.put("messages", messages);
            requestBody.put("temperature", 0.7);
            requestBody.put("max_tokens", 500);

            String response = webClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .body(BodyInserters.fromValue(requestBody))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(30))
                    .block();

            JsonNode jsonNode = objectMapper.readTree(response);
            String reply = jsonNode.path("choices")
                    .get(0)
                    .path("message")
                    .path("content")
                    .asText();

            return reply != null && !reply.isEmpty() ? reply : "답변을 생성할 수 없습니다.";
        } catch (Exception e) {
            throw new RuntimeException("OpenAI API 호출 중 오류가 발생했습니다: " + e.getMessage(), e);
        }
    }

    public String generateAnswer(String content) {
        if (apiKey == null || apiKey.isEmpty()) {
            throw new RuntimeException("OpenAI API 키가 설정되지 않았습니다. application.properties에 openai.api.key를 설정해주세요.");
        }

        try {
            //  1) 먼저 Python 전처리 수행
            String preprocessedContent = preprocessWithPython(content);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", model);

            List<Map<String, String>> messages = List.of(
                    Map.of("role", "system",
                           "content", "당신은 전문적인 콘텐츠 작성자입니다. 주어진 내용에 대해 적절하고 도움이 되는 답변을 한국어로 작성합니다."),
                    Map.of("role", "user",
                           "content",
                                   "다음 내용에 대해 적절한 답변을 한국어로 작성해주세요.\n\n"
                                           + "원본 내용:\n" + content + "\n\n"
                                           + "전처리된 내용:\n" + preprocessedContent)
            );

            requestBody.put("messages", messages);
            requestBody.put("temperature", 0.7);
            requestBody.put("max_tokens", 1000);

            String response = webClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .body(BodyInserters.fromValue(requestBody))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(30))
                    .block();

            JsonNode jsonNode = objectMapper.readTree(response);
            String answer = jsonNode.path("choices")
                    .get(0)
                    .path("message")
                    .path("content")
                    .asText();

            return answer != null && !answer.isEmpty() ? answer : "답변을 생성할 수 없습니다.";
        } catch (Exception e) {
            throw new RuntimeException("OpenAI API 호출 중 오류가 발생했습니다: " + e.getMessage(), e);
        }
    }
}
