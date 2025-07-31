package com.example.nightingale.service;

import jakarta.annotation.PostConstruct;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelRequest;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelResponse;

import java.util.Base64;

@Service
public class BedrockService {

    @Value("${aws.accessKeyId}")
    private String awsAccessKeyId;

    @Value("${aws.secretKey}")
    private String awsSecretKey;

    @Value("${aws.region}")
    private String awsRegion;

    private BedrockRuntimeClient bedrockClient;
    private final String MODEL_ID = "anthropic.claude-3-sonnet-20240229-v1:0";
    private final String SYSTEM_PROMPT = "당신은 주어진 데이터를 분석하여 요청된 JSON 형식으로만 변환하는 자동화된 데이터 추출 시스템입니다. 절대로 설명이나 추가적인 텍스트 없이, 순수한 JSON 객체 하나만을 출력해야 합니다.";

    @PostConstruct
    public void init() {
        AwsBasicCredentials credentials = AwsBasicCredentials.create(awsAccessKeyId, awsSecretKey);
        this.bedrockClient = BedrockRuntimeClient.builder()
                .region(Region.of(awsRegion))
                .credentialsProvider(StaticCredentialsProvider.create(credentials))
                .build();
    }

    public String extractJsonFromImage(byte[] imageBytes) {
        String base64Image = Base64.getEncoder().encodeToString(imageBytes);
        String userPrompt = """
                제공된 호텔 요금 달력 이미지를 분석해서, 아래 JSON 형식에 맞춰 데이터를 채워주세요.
                {
                  "hotelName": "호텔이름",
                  "year": 2025,
                  "month": 7,
                  "rateCalendar": [
                    {
                      "roomType": "객실타입명",
                      "dailyRates": [
                        {"day": 1, "rate": 150000},
                        {"day": 2, "rate": 150000}
                      ]
                    }
                  ]
                }
                """;

        // 1. 이미지 콘텐츠 블록 생성
        JSONObject imageContent = new JSONObject()
                .put("type", "image")
                .put("source", new JSONObject()
                        .put("type", "base64")
                        .put("media_type", "image/jpeg")
                        .put("data", base64Image));

        // 2. 텍스트 프롬프트 블록 생성
        JSONObject textContent = new JSONObject()
                .put("type", "text")
                .put("text", userPrompt);

        // 3. 두 블록을 content 배열에 담기
        JSONArray contentArray = new JSONArray().put(imageContent).put(textContent);

        return invokeModel(SYSTEM_PROMPT, contentArray);
    }

    public String extractJsonFromText(String textContent) {
        String userPrompt = """
                제공된 호텔 요금 관련 텍스트를 분석해서, 아래 JSON 형식에 맞춰 데이터를 채워주세요. 날짜는 반드시 "YYYY-MM-DD" 형식으로 변환해야 합니다.
                {
                  "hotelName": "호텔이름",
                  "rateInfo": [
                    {
                      "roomType": "객실타입명",
                      "startDate": "YYYY-MM-DD",
                      "endDate": "YYYY-MM-DD",
                      "applicableDays": "주중/금/토 등",
                      "rate": 100000
                    }
                  ]
                }
                """;

        // 원본 텍스트 내용과 프롬프트를 합쳐서 하나의 텍스트 블록으로 만듦
        String combinedText = "분석할 데이터:\n" + textContent + "\n\n요청사항:\n" + userPrompt;

        JSONObject content = new JSONObject()
                .put("type", "text")
                .put("text", combinedText);

        JSONArray contentArray = new JSONArray().put(content);

        return invokeModel(SYSTEM_PROMPT, contentArray);
    }

    private String invokeModel(String systemPrompt, JSONArray contentArray) {
        JSONObject message = new JSONObject()
                .put("role", "user")
                .put("content", contentArray);

        JSONObject payload = new JSONObject()
                .put("anthropic_version", "bedrock-2023-05-31")
                .put("max_tokens", 4096)
                .put("system", systemPrompt)
                .put("messages", new JSONArray().put(message));

        SdkBytes body = SdkBytes.fromUtf8String(payload.toString());

        InvokeModelRequest request = InvokeModelRequest.builder()
                .modelId(MODEL_ID)
                .contentType("application/json")
                .body(body)
                .build();

        try {
            InvokeModelResponse response = bedrockClient.invokeModel(request);
            JSONObject responseBody = new JSONObject(response.body().asUtf8String());
            String rawResponse = responseBody.getJSONArray("content").getJSONObject(0).getString("text");

            if (rawResponse.contains("{") && rawResponse.contains("}")) {
                return rawResponse.substring(rawResponse.indexOf('{'), rawResponse.lastIndexOf('}') + 1);
            }
            return rawResponse;
        } catch (Exception e) {
            e.printStackTrace();
            return "{\"error\": \"Failed to invoke Bedrock model: " + e.getMessage() + "\"}";
        }
    }
}