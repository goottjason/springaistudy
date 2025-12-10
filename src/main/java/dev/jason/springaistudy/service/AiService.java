package dev.jason.springaistudy.service;

import dev.jason.springaistudy.dto.EsgRatingProviderResponseDTO;
import dev.jason.springaistudy.entity.ChatEntity;
import dev.jason.springaistudy.repository.ChatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiService {
    private final ChatModel chatModel;
    private final EmbeddingModel embeddingModel;
    private final ChatMemoryRepository chatMemoryRepository;
    private final ChatRepository chatRepository;
    private final ChatClient chatClient;

    /**
     * 일반 생성 (동기)
     */
    public EsgRatingProviderResponseDTO generateEsgRatingProviderList(String text) {
        log.info("AI generate 요청: {}", text);


        SystemMessage systemMessage = new SystemMessage("");
        UserMessage userMessage = new UserMessage(text);
        AssistantMessage assistantMessage = new AssistantMessage("");

        // 옵션 (application.yaml은 무시되는건가?)

        // 프롬프트
        Prompt prompt = new Prompt(List.of(systemMessage, userMessage, assistantMessage));

        // 요청 및 응답
        return chatClient.prompt(prompt)
                .call()
                .entity(EsgRatingProviderResponseDTO.class);

    }

    /**
     * 스트리밍 생성 (비동기)
     */
    public Flux<String> generateStream(String text) {
        log.info("AI generateStream 요청: {}", text);

        // 유저&페이지별 ChatMemory를 관리하기 위한 key (우선은 명시적으로)
        String userId = "goottjason" + "_" + "1"; // 유저별로 히스토리 관리

        // 전체 대화 저장용
        ChatEntity chatUserEntity = new ChatEntity();
        chatUserEntity.setUserId(userId);
        chatUserEntity.setType(MessageType.USER);
        chatUserEntity.setContent(text);

        ChatMemory chatMemory = MessageWindowChatMemory.builder()
                .maxMessages(20)
                .chatMemoryRepository(chatMemoryRepository)
                .build();
        chatMemory.add(userId, new UserMessage(text)); // 신규 메시지도 추가

        /*SystemMessage systemMessage = new SystemMessage(
                "당신은 친절한 한국어 ESG 전문 AI 어시스턴트입니다.\n" +
                        "반드시 한국어로만 답변하세요.\n" +
                        "답변은 명확하고 읽기 쉽게 작성하세요.\n" +
                        "적절한 띄어쓰기와 문장 부호를 사용하세요.\n" +
                        "각 문장은 줄바꿈으로 구분하세요."
        );
        UserMessage userMessage = new UserMessage(text);*/

        // 프롬프트
        Prompt prompt = new Prompt(chatMemory.get(userId));

        // 응답 메시지를 저장할 임시 버퍼
        StringBuilder responseBuffer = new StringBuilder();

        // 요청 및 응답
        return chatClient.prompt(prompt)
                .stream()
                .content()
                .map(token -> {
                    responseBuffer.append(token);
                    return token;
                })
                .filter(token -> token != null && !token.isBlank())   // ← 공백/빈 토큰 제거
                .buffer(5)        // 처음 N개 모았다가
                .flatMapIterable(list -> {   // 한 번에 문자열로 합쳐서 방출
                    String merged = list.stream()
                            .filter(s -> !s.isBlank())
                            .collect(Collectors.joining());
                    return merged.isEmpty() ? List.of() : List.of(merged);
                })
                .doOnNext(token -> {
                    responseBuffer.append(token);
                    log.info("토큰: {}", token);
                })
                .doOnComplete(() -> {

                    chatMemory.add(userId, new AssistantMessage(responseBuffer.toString()));
                    chatMemoryRepository.saveAll(userId, chatMemory.get(userId));

                    // 전체 대화 저장용
                    ChatEntity chatAssistantEntity = new ChatEntity();
                    chatAssistantEntity.setUserId(userId);
                    chatAssistantEntity.setType(MessageType.ASSISTANT);
                    chatAssistantEntity.setContent(responseBuffer.toString());

                    chatRepository.saveAll(List.of(chatUserEntity, chatAssistantEntity));

                });
        /*return chatModel.stream(prompt)
                .map(response -> response.getResult().getOutput().getText())
                .filter(token -> token != null && !token.isBlank())   // ← 공백/빈 토큰 제거
                .buffer(5)        // 처음 N개 모았다가
                .flatMapIterable(list -> {   // 한 번에 문자열로 합쳐서 방출
                    String merged = list.stream()
                            .filter(s -> !s.isBlank())
                            .collect(Collectors.joining());
                    return merged.isEmpty() ? List.of() : List.of(merged);
                })
                .doOnNext(token -> {
                    responseBuffer.append(token);
                    log.info("토큰: {}", token);
                })
                .doOnComplete(() -> {

                    chatMemory.add(userId, new AssistantMessage(responseBuffer.toString()));
                    chatMemoryRepository.saveAll(userId, chatMemory.get(userId));

                    // 전체 대화 저장용
                    ChatEntity chatAssistantEntity = new ChatEntity();
                    chatAssistantEntity.setUserId(userId);
                    chatAssistantEntity.setType(MessageType.ASSISTANT);
                    chatAssistantEntity.setContent(responseBuffer.toString());

                    chatRepository.saveAll(List.of(chatUserEntity, chatAssistantEntity));

                });*/
    }

    /**
     * 텍스트 임베딩
     */
    public List<float[]> generateEmbedding(List<String> texts) {
        log.info("AI embedding 요청: {}개 텍스트", texts.size());

        EmbeddingRequest request = new EmbeddingRequest(texts, null);
        EmbeddingResponse response = embeddingModel.call(request);

        List<float[]> embeddings = response.getResults().stream()
                .map(embedding -> embedding.getOutput())  // ✅ float[] 반환
                .toList();

        log.info("✅ 임베딩 생성 완료: {}개 벡터, 차원: {}",
                embeddings.size(),
                embeddings.isEmpty() ? 0 : embeddings.get(0).length);

        return embeddings;
    }

    /**
     * 단일 텍스트 임베딩
     */
    public float[] generateEmbedding(String text) {
        return generateEmbedding(List.of(text)).get(0);
    }

    @Transactional(readOnly = true)
    public List<ChatEntity> readAllChats(String userId) {
        return chatRepository.findByUserIdOrderByCreatedAtAsc(userId);
    }
}
