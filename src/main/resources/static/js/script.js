// ==================== jQuery Ready ====================
$(document).ready(function() {

  // ==================== 채팅 기능 ====================
  const $chatInput = $('#chatInput'); // 메시지를 입력하세요...
  const $sendBtn = $('#sendBtn');
  const $chatBody = $('#chatBody');
  const userId = 'goottjason_1';
  // 대화 기록 불러오기
  async function loadChatHistory() {
    const response = await fetch(`/chat/history/${userId}`, {
      method: 'POST'
    });
    const messages = await response.json();
    messages.forEach(msg => {
      const msgDiv = document.createElement('div');
      msgDiv.classList.add('message', msg.type === 'USER' ? 'user' : 'bot');
      msgDiv.textContent = msg.content;
      chatDiv.appendChild(msgDiv);
    });
    chatDiv.scrollTop = chatDiv.scrollHeight;
  }

  // 메시지 전송 함수
  async function sendMessage() {
    const message = $chatInput.val().trim();

    if (message === '') return;

    // 사용자 메시지 추가
    addMessage(message, 'user');

    // 입력창 초기화
    $chatInput.val('');

    // AI 스트리밍 응답 처리
    await streamAiResponse(message);
  }

  async function streamAiResponse(text) {
    try {
      const response = await fetch('/api/generate-stream', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ prompt: text }),  // ✅ 'prompt'로 수정
      });

      if (!response.ok) {
        throw new Error(`HTTP error! status: ${response.status}`);
      }

      const reader = response.body.getReader();
      const decoder = new TextDecoder('utf-8');

      const messageId = 'msg-' + Date.now();
      const timeString = getTimeString();

      const messageHtml = `
        <div class="chat-message bot" id="${messageId}">
          <div class="message-avatar">🤖</div>
          <div class="message-content">
            <p class="streaming-text"></p>
            <span class="message-time">${timeString}</span>
          </div>
        </div>
      `;

      $chatBody.append(messageHtml);
      const $streamingText = $(`#${messageId} .streaming-text`);

      let fullText = '';  // ✅ 전체 텍스트 누적
      let buffer = '';

      while (true) {
        const { value, done } = await reader.read();
        if (done) {
          console.log('✅ 스트리밍 완료');
          break;
        }

        // 청크를 버퍼에 추가
        buffer += decoder.decode(value, { stream: true });

        // ✅ SSE 형식 파싱: "data:텍스트\n\n"로 구분
        const lines = buffer.split('\n');

        // 마지막 불완전한 줄은 버퍼에 보관
        buffer = lines.pop() || '';

        lines.forEach(line => {
          // "data:" 접두사 제거
          if (line.startsWith('data:')) {
            const content = line.substring(5);  // "data:" 제거

            // 빈 줄이 아니면 누적
            if (content.trim() !== '') {
              fullText += content;

              // 화면에 표시
              const formattedText = formatMarkdown(fullText);
              $streamingText.html(formattedText);

              // 자동 스크롤
              $chatBody.scrollTop($chatBody[0].scrollHeight);
            }
          }
        });
      }

      // 완료 후 빈 텍스트 확인
      if (fullText.trim() === '') {
        $streamingText.html('⚠️ 응답이 비어있습니다.');
      }

    } catch (error) {
      console.error('❌ 스트리밍 에러:', error);
      addMessage('⚠️ 응답을 받는 중 오류가 발생했습니다.', 'bot');
    }
  }

  // 간단한 마크다운 포맷팅 (가독성 개선)
  function formatMarkdown(text) {
    return text
      .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')  // **굵게**
      .replace(/\n\n/g, '<br><br>')                       // 문단 구분
      .replace(/\n- /g, '<br>• ')                         // 리스트
      .replace(/\n/g, '<br>');                            // 줄바꿈
  }

  // 시간 문자열 생성
  function getTimeString() {
    const now = new Date();
    const hours = now.getHours();
    const minutes = String(now.getMinutes()).padStart(2, '0');
    const ampm = hours >= 12 ? '오후' : '오전';
    const displayHours = hours > 12 ? hours - 12 : (hours === 0 ? 12 : hours);
    return `${ampm} ${displayHours}:${minutes}`;
  }

  // 메시지 추가 함수
  function addMessage(text, type) {
    const timeString = getTimeString();

    const messageHtml = `
      <div class="chat-message ${type}">
        <div class="message-avatar">${type === 'bot' ? '🤖' : '👤'}</div>
        <div class="message-content">
          <p>${text}</p>
          <span class="message-time">${timeString}</span>
        </div>
      </div>
    `;

    $chatBody.append(messageHtml);
    $chatBody.scrollTop($chatBody[0].scrollHeight); // ?
  }

  // 이벤트 리스너 (jQuery 방식)
  $sendBtn.on('click', sendMessage);

  $chatInput.on('keypress', function(e) {
    if (e.key === 'Enter') {
      sendMessage();
    }
  });

  // ==================== To-Do 카드 드래그앤드롭 ====================
  let draggedElement = null;

  $('.todo-card').each(function() {
    const $card = $(this);

    // 드래그 가능하도록 설정
    $card.attr('draggable', 'true');

    // dragstart 이벤트
    $card.on('dragstart', function() {
      draggedElement = this;
      setTimeout(() => {
        $(this).css('opacity', '0.5');
      }, 0);
    });

    // dragend 이벤트
    $card.on('dragend', function() {
      setTimeout(() => {
        $(this).css('opacity', '1');
        draggedElement = null;
      }, 0);
    });

    // dragover 이벤트
    $card.on('dragover', function(e) {
      e.preventDefault();
    });

    // drop 이벤트
    $card.on('drop', function(e) {
      e.preventDefault();

      if (this !== draggedElement) {
        const $allCards = $('.todo-card');
        const draggedIndex = $allCards.index(draggedElement);
        const droppedIndex = $allCards.index(this);

        if (draggedIndex < droppedIndex) {
          $(this).after(draggedElement);
        } else {
          $(this).before(draggedElement);
        }
      }
    });
  });

  // ==================== 네비게이션 아이콘 클릭 ====================
  $('.nav-icon').on('click', function() {
    $('.nav-icon').removeClass('active');
    $(this).addClass('active');
  });

  // ==================== 초기 환영 메시지 ====================
  console.log('ESG A.gent 시스템이 시작되었습니다! 🚀');
});
