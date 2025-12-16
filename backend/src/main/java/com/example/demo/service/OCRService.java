package com.example.demo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@Service
public class OCRService {

    private final ObjectMapper objectMapper;
    private static final String TEMP_DIR = System.getProperty("java.io.tmpdir");
    private static final String PYTHON_SCRIPT_DIR = "../python-preprocessing";
    private final String pythonCommand;
    
    @Value("${tesseract.cmd:}")
    private String tesseractCmdFromConfig;

    public OCRService() {
        this.objectMapper = new ObjectMapper();
        this.pythonCommand = detectPythonCommand();
    }

    /**
     * Python 실행 명령어 자동 감지
     * 1. 가상환경이 있으면 가상환경의 Python 사용
     * 2. 없으면 시스템 Python 사용
     */
    private String detectPythonCommand() {
        File scriptDir = new File(PYTHON_SCRIPT_DIR);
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
            System.out.println("[OCR] 가상환경 Python 발견: " + venvPython.getAbsolutePath());
            return venvPython.getAbsolutePath();
        } else {
            System.out.println("[OCR] 가상환경이 없습니다. 시스템 Python을 사용합니다.");
            // 시스템 Python 사용 (python3 우선, 없으면 python)
            return "python";
        }
    }

    /**
     * 이미지 파일을 받아서 OCR 수행
     * @param imageBytes 이미지 바이트 배열
     * @param filename 파일명
     * @return OCR 결과 텍스트
     */
    public String performOCR(byte[] imageBytes, String filename) {
        File tempFile = null;
        try {
            System.out.println("====== [OCR] OCR 시작 ======");
            System.out.println("[OCR] 이미지 파일 크기: " + imageBytes.length + " bytes");
            
            // 임시 파일 생성 (python-preprocessing 디렉터리 내에 생성)
            String extension = getFileExtension(filename);
            File scriptDir = new File(PYTHON_SCRIPT_DIR);
            
            // python-preprocessing 디렉터리가 없으면 생성
            if (!scriptDir.exists()) {
                scriptDir.mkdirs();
            }
            
            // 임시 파일을 python-preprocessing 디렉터리 내에 생성
            tempFile = File.createTempFile("ocr_", extension, scriptDir);
            tempFile.deleteOnExit();
            
            // 이미지 바이트를 파일로 저장
            Files.write(tempFile.toPath(), imageBytes);
            
            // 파일이 제대로 생성되었는지 확인
            if (!tempFile.exists() || tempFile.length() == 0) {
                throw new RuntimeException("임시 이미지 파일 생성 실패");
            }
            
            System.out.println("[OCR] 임시 파일 생성 완료: " + tempFile.getAbsolutePath());
            System.out.println("[OCR] 파일 크기: " + tempFile.length() + " bytes");
            System.out.println("[OCR] 파일 존재 여부: " + tempFile.exists());
            
            // 절대 경로를 사용 (Python이 자동으로 경로 구분자를 처리함)
            String imagePath = tempFile.getAbsolutePath();
            
            // Python OCR 스크립트 실행
            ProcessBuilder pb = new ProcessBuilder(
                    pythonCommand, "ocr.py", imagePath, "kor+eng"
            );
            
            pb.directory(scriptDir);
            // stderr는 별도로 읽어 JSON 파싱을 방해하지 않도록 분리
            pb.redirectErrorStream(false);
            
            // 가상환경을 사용하는 경우 PATH에 가상환경 경로 추가
            Map<String, String> env = pb.environment();
            String currentPath = env.get("PATH");
            
            // tesseract.cmd 설정이 있으면 환경변수로 전달
            if (tesseractCmdFromConfig != null && !tesseractCmdFromConfig.isBlank()) {
                env.put("TESSERACT_CMD", tesseractCmdFromConfig);
                System.out.println("[OCR] application.properties의 tesseract.cmd 사용: " + tesseractCmdFromConfig);
            }
            
            if (pythonCommand.contains("venv")) {
                // 가상환경 경로 추출
                File venvDir = new File(pythonCommand).getParentFile().getParentFile();
                File scriptsDir = new File(venvDir, "Scripts");
                File binDir = new File(venvDir, "bin");
                
                String newPath = currentPath;
                if (scriptsDir.exists()) {
                    newPath = scriptsDir.getAbsolutePath() + File.pathSeparator + newPath;
                } else if (binDir.exists()) {
                    newPath = binDir.getAbsolutePath() + File.pathSeparator + newPath;
                }
                
                if (!newPath.equals(currentPath)) {
                    env.put("PATH", newPath);
                    System.out.println("[OCR] 가상환경 PATH 추가: " + newPath);
                }
            }
            
            System.out.println("[OCR] 실행 디렉터리: " + pb.directory().getAbsolutePath());
            System.out.println("[OCR] Python 명령어: " + pythonCommand);
            System.out.println("[OCR] 전체 명령어: " + String.join(" ", pb.command()));
            
            Process process = pb.start();
            
            // Python stdout / stderr 읽기
            byte[] stdoutBytes = process.getInputStream().readAllBytes();
            byte[] stderrBytes = process.getErrorStream().readAllBytes();
            int exitCode = process.waitFor();
            
            String output = new String(stdoutBytes, StandardCharsets.UTF_8);
            String errorOutput = new String(stderrBytes, StandardCharsets.UTF_8);
            
            System.out.println("[OCR] 프로세스 종료 코드: " + exitCode);
            System.out.println("[OCR] raw output:");
            System.out.println(output);
            if (!errorOutput.isEmpty()) {
                System.out.println("[OCR] stderr:");
                System.out.println(errorOutput);
            }
            
            if (exitCode != 0) {
                throw new RuntimeException("OCR 처리 실패 (exitCode=" + exitCode + "): " + output);
            }
            
            // JSON 파싱
            JsonNode root;
            try {
                root = objectMapper.readTree(output);
            } catch (Exception e) {
                System.out.println("[OCR] JSON 파싱 실패. 원본 출력: " + output);
                if (!errorOutput.isEmpty()) {
                    System.out.println("[OCR] stderr 내용: " + errorOutput);
                }
                throw new RuntimeException("Python 스크립트 출력을 JSON으로 파싱할 수 없습니다: " + output + " | stderr: " + errorOutput);
            }
            
            boolean success = root.path("success").asBoolean(false);
            if (!success) {
                String error = root.path("error").asText("알 수 없는 오류");
                throw new RuntimeException("OCR 처리 실패: " + error);
            }
            
            String ocrText = root.path("text").asText("");
            double confidence = root.path("confidence").asDouble(0.0);
            
            System.out.println("[OCR] 추출된 텍스트: " + ocrText);
            System.out.println("[OCR] 신뢰도: " + confidence);
            System.out.println("====== [OCR] OCR 종료 ======");
            
            return ocrText;
            
        } catch (Exception e) {
            System.out.println("[OCR] OCR 처리 중 예외 발생: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("OCR 처리 중 오류가 발생했습니다: " + e.getMessage(), e);
        } finally {
            // 임시 파일 삭제 (프로세스 완료 후)
            if (tempFile != null && tempFile.exists()) {
                boolean deleted = tempFile.delete();
                System.out.println("[OCR] 임시 파일 삭제: " + deleted);
            }
        }
    }

    /**
     * Base64 인코딩된 이미지를 받아서 OCR 수행
     * @param base64Image Base64 인코딩된 이미지 문자열
     * @return OCR 결과 텍스트
     */
    public String performOCRFromBase64(String base64Image) {
        try {
            // Base64 디코딩
            String base64Data = base64Image;
            if (base64Image.contains(",")) {
                base64Data = base64Image.substring(base64Image.indexOf(",") + 1);
            }
            
            byte[] imageBytes = Base64.getDecoder().decode(base64Data);
            
            // 임시 파일명 생성 (확장자 추정)
            String extension = ".png"; // 기본값
            if (base64Image.startsWith("data:image/jpeg") || base64Image.startsWith("data:image/jpg")) {
                extension = ".jpg";
            } else if (base64Image.startsWith("data:image/png")) {
                extension = ".png";
            }
            
            return performOCR(imageBytes, "image" + extension);
            
        } catch (Exception e) {
            throw new RuntimeException("Base64 이미지 디코딩 중 오류가 발생했습니다: " + e.getMessage(), e);
        }
    }

    /**
     * 파일 확장자 추출
     */
    private String getFileExtension(String filename) {
        if (filename == null || filename.isEmpty()) {
            return ".png";
        }
        int lastDot = filename.lastIndexOf('.');
        if (lastDot == -1) {
            return ".png";
        }
        return filename.substring(lastDot);
    }
}

