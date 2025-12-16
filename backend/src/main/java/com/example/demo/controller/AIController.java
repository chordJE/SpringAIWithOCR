package com.example.demo.controller;

import com.example.demo.service.OpenAIService;
import com.example.demo.service.OCRService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
@CrossOrigin(origins = "*")
public class AIController {

    @Autowired
    private OpenAIService openAIService;

    @Autowired
    private OCRService ocrService;

    @PostMapping("/reply")
    public ResponseEntity<Map<String, String>> generateReply(@RequestBody Map<String, String> request) {
        Map<String, String> response = new HashMap<>();
        
        try {
            String comment = request.get("comment");
            if (comment == null || comment.trim().isEmpty()) {
                response.put("error", "댓글 내용이 없습니다.");
                return ResponseEntity.badRequest().body(response);
            }

            String reply = openAIService.generateReply(comment);
            response.put("reply", reply);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            response.put("error", "답변 생성 중 오류가 발생했습니다: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    @PostMapping("/answer")
    public ResponseEntity<Map<String, String>> generateAnswer(@RequestBody Map<String, Object> request) {
        Map<String, String> response = new HashMap<>();
        
        try {
            String content = (String) request.get("content");
            if (content == null || content.trim().isEmpty()) {
                response.put("error", "내용이 없습니다.");
                return ResponseEntity.badRequest().body(response);
            }

            String answer = openAIService.generateAnswer(content);
            response.put("answer", answer);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            response.put("error", "답변 생성 중 오류가 발생했습니다: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 이미지 업로드 및 OCR 기반 질문
     * 이미지를 받아서 OCR을 수행하고, 추출된 텍스트를 바탕으로 OpenAI 챗봇에게 질문합니다.
     */
    @PostMapping(value = "/ocr-question", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> ocrQuestion(
            @RequestParam("image") MultipartFile imageFile,
            @RequestParam(value = "question", required = false, defaultValue = "이 이미지의 내용을 설명해주세요.") String question) {
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            // 이미지 파일 검증
            if (imageFile == null || imageFile.isEmpty()) {
                response.put("error", "이미지 파일이 없습니다.");
                return ResponseEntity.badRequest().body(response);
            }
            
            // 이미지 크기 제한 (10MB)
            if (imageFile.getSize() > 10 * 1024 * 1024) {
                response.put("error", "이미지 파일 크기는 10MB 이하여야 합니다.");
                return ResponseEntity.badRequest().body(response);
            }
            
            // OCR 수행
            String ocrText = ocrService.performOCR(imageFile.getBytes(), imageFile.getOriginalFilename());
            
            if (ocrText == null || ocrText.trim().isEmpty()) {
                // OCR 실패 시 OpenAI 비전 모델로 직접 읽어서 번역/추출
                String visionText = openAIService.translateImage(imageFile.getBytes(), imageFile.getOriginalFilename(), "ko");
                if (visionText == null || visionText.trim().isEmpty()) {
                    response.put("error", "이미지에서 텍스트를 추출할 수 없습니다.");
                    response.put("ocr_text", "");
                    return ResponseEntity.badRequest().body(response);
                }
                ocrText = visionText;
            }
            
            // OCR 결과를 바탕으로 OpenAI에 질문
            String prompt = question + "\n\n다음은 이미지에서 추출한 텍스트입니다:\n" + ocrText;
            String answer = openAIService.generateAnswer(prompt);
            
            response.put("success", true);
            response.put("ocr_text", ocrText);
            response.put("question", question);
            response.put("answer", answer);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            response.put("error", "OCR 처리 또는 답변 생성 중 오류가 발생했습니다: " + e.getMessage());
            response.put("success", false);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * Base64 인코딩된 이미지로 OCR 기반 질문
     */
    @PostMapping("/ocr-question-base64")
    public ResponseEntity<Map<String, Object>> ocrQuestionBase64(@RequestBody Map<String, String> request) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            String base64Image = request.get("image");
            String question = request.getOrDefault("question", "이 이미지의 내용을 설명해주세요.");
            
            if (base64Image == null || base64Image.trim().isEmpty()) {
                response.put("error", "이미지 데이터가 없습니다.");
                return ResponseEntity.badRequest().body(response);
            }
            
            // OCR 수행
            String ocrText = ocrService.performOCRFromBase64(base64Image);
            
            if (ocrText == null || ocrText.trim().isEmpty()) {
                // OCR 실패 시 OpenAI 비전 모델로 직접 읽어서 번역/추출
                String visionText = openAIService.translateImageBase64(base64Image, "ko");
                if (visionText == null || visionText.trim().isEmpty()) {
                    response.put("error", "이미지에서 텍스트를 추출할 수 없습니다.");
                    response.put("ocr_text", "");
                    return ResponseEntity.badRequest().body(response);
                }
                ocrText = visionText;
            }
            
            // OCR 결과를 바탕으로 OpenAI에 질문
            String prompt = question + "\n\n다음은 이미지에서 추출한 텍스트입니다:\n" + ocrText;
            String answer = openAIService.generateAnswer(prompt);
            
            response.put("success", true);
            response.put("ocr_text", ocrText);
            response.put("question", question);
            response.put("answer", answer);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            response.put("error", "OCR 처리 또는 답변 생성 중 오류가 발생했습니다: " + e.getMessage());
            response.put("success", false);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * 이미지 자체를 OpenAI 비전 모델에 전달해 번역
     */
    @PostMapping(value = "/image-translate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> translateImage(
            @RequestParam("image") MultipartFile imageFile,
            @RequestParam(value = "targetLang", required = false, defaultValue = "ko") String targetLang) {

        Map<String, Object> response = new HashMap<>();

        try {
            if (imageFile == null || imageFile.isEmpty()) {
                response.put("error", "이미지 파일이 없습니다.");
                return ResponseEntity.badRequest().body(response);
            }

            if (imageFile.getSize() > 10 * 1024 * 1024) {
                response.put("error", "이미지 파일 크기는 10MB 이하여야 합니다.");
                return ResponseEntity.badRequest().body(response);
            }

            String translated = openAIService.translateImage(imageFile.getBytes(), imageFile.getOriginalFilename(), targetLang);

            response.put("success", true);
            response.put("translated_text", translated);
            response.put("target_lang", targetLang);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("error", "이미지 번역 중 오류가 발생했습니다: " + e.getMessage());
            response.put("success", false);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * Base64 이미지 데이터를 OpenAI 비전 모델에 전달해 번역
     */
    @PostMapping("/image-translate-base64")
    public ResponseEntity<Map<String, Object>> translateImageBase64(@RequestBody Map<String, String> request) {
        Map<String, Object> response = new HashMap<>();

        try {
            String base64Image = request.get("image");
            String targetLang = request.getOrDefault("targetLang", "ko");

            if (base64Image == null || base64Image.trim().isEmpty()) {
                response.put("error", "이미지 데이터가 없습니다.");
                return ResponseEntity.badRequest().body(response);
            }

            String translated = openAIService.translateImageBase64(base64Image, targetLang);

            response.put("success", true);
            response.put("translated_text", translated);
            response.put("target_lang", targetLang);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("error", "이미지 번역 중 오류가 발생했습니다: " + e.getMessage());
            response.put("success", false);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> response = new HashMap<>();
        response.put("status", "ok");
        response.put("message", "AI 서비스가 정상적으로 작동 중입니다.");
        return ResponseEntity.ok(response);
    }
}

