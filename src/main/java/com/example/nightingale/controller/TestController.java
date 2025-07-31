package com.example.nightingale.controller;

import com.example.nightingale.service.BedrockService;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/test")
@RequiredArgsConstructor
public class TestController {

    private final BedrockService bedrockService;

    @PostMapping("/extract")
    public ResponseEntity<String> extractData(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("{\"error\": \"File is empty\"}");
        }

        try {
            String contentType = file.getContentType();
            String resultJson;

            if (contentType == null) {
                return ResponseEntity.badRequest().body("{\"error\": \"Could not determine file type\"}");
            }

            if (contentType.startsWith("image/")) {
                resultJson = bedrockService.extractJsonFromImage(file.getBytes());
            } else if (contentType.equals("application/pdf")) {
                try (PDDocument document = Loader.loadPDF(file.getBytes())) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    String text = stripper.getText(document);
                    resultJson = bedrockService.extractJsonFromText(text);
                }
            } else { // Excel, CSV, TXT 등 텍스트 기반 파일 처리
                String textContent = new String(file.getBytes());
                resultJson = bedrockService.extractJsonFromText(textContent);
            }

            // JSON 형식으로 응답하기 위해 헤더 설정
            return ResponseEntity.ok().header("Content-Type", "application/json; charset=UTF-8").body(resultJson);

        } catch (IOException e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body("{\"error\": \"Failed to process file: " + e.getMessage() + "\"}");
        }
    }

}
