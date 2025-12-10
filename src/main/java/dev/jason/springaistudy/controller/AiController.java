package dev.jason.springaistudy.controller;

import dev.jason.springaistudy.dto.EsgRatingProviderResponseDTO;
import dev.jason.springaistudy.entity.ChatEntity;
import dev.jason.springaistudy.service.AiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@Slf4j
public class AiController {
    private final AiService aiService;
    private final ChatModel chatModel;



    // --------------------------------------------------------------------------
    @PostMapping("/api/generate-esg-rating-provider-list")
    @ResponseBody
    public EsgRatingProviderResponseDTO generateEsgRatingProviderList(
            @RequestBody Map<String, String> request // 클라이언트가 JSON 형태로 요청
    ) {
        log.info("요청: {}", request);

        // 요청에 대한 여러 필드명 지원 + null 체크
        String prompt = request.getOrDefault(
                "prompt", request.getOrDefault(
                        "message", request.getOrDefault(
                                "text", "")));

        return aiService.generateEsgRatingProviderList(prompt);
    }

    /**
     * 스트리밍 생성 (비동기)
     * POST /api/generate-stream
     * Body: { "prompt": "ESG에 대해 자세히 알려줘" }
     */
    @PostMapping(
            value = "/api/generate-stream",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE + ";charset=UTF-8"  // ✅ UTF-8 명시
    )
    @ResponseBody
    public Flux<String> generateStream(
            @RequestBody Map<String, String> request
    ) {
        log.info("스트리밍 생성 요청 전체: {}", request);

        // ✅ 여러 필드명 지원 + null 체크
        String prompt = request.getOrDefault("prompt",
                request.getOrDefault("message",
                        request.getOrDefault("text", "")));

        log.info("추출된 prompt: {}", prompt);

        if (prompt == null || prompt.isBlank()) {
            return Flux.just("data: 에러: prompt가 비어있습니다\n\n");
        }

        return aiService.generateStream(prompt);
    }

    /**
     * 임베딩 생성
     * POST /api/embedding
     * Body: { "text": "친환경 경영" }
     */
    @PostMapping("/api/embedding")
    @ResponseBody
    public Map<String, Object> embedding(@RequestBody Map<String, String> request) {
        log.info("임베딩 요청: {}", request);

        String text = request.getOrDefault("text", "");

        if (text == null || text.isBlank()) {
            return Map.of("error", "text가 비어있습니다");
        }

        float[] embedding = aiService.generateEmbedding(text);

        return Map.of(
                "text", text,
                "embedding", embedding,
                "dimension", embedding.length
        );
    }

    /**
     * 다중 임베딩 생성
     * POST /api/embeddings
     * Body: { "texts": ["ESG", "친환경", "지속가능성"] }
     */
    @PostMapping("/api/embeddings")
    @ResponseBody
    public Map<String, Object> embeddings(@RequestBody Map<String, List<String>> request) {
        log.info("다중 임베딩 요청: {}", request);

        List<String> texts = request.get("texts");

        if (texts == null || texts.isEmpty()) {
            return Map.of("error", "texts가 비어있습니다");
        }

        List<float[]> embeddings = aiService.generateEmbedding(texts);

        return Map.of(
                "texts", texts,
                "embeddings", embeddings,
                "count", embeddings.size(),
                "dimension", embeddings.isEmpty() ? 0 : embeddings.get(0).length
        );
    }

    @ResponseBody
    @PostMapping("/chat/history/{userid}")
    public List<ChatEntity> getChatHistory(@PathVariable("userid") String userId) {
        return aiService.readAllChats(userId);
    }
}
