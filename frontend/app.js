// API 설정
const API_BASE_URL = 'http://localhost:8080/api/ai';

// DOM 요소
const contentInput = document.getElementById('content-input');
const generateBtn = document.getElementById('generate-btn');
const answerOutput = document.getElementById('answer-output');
const loadingDiv = document.getElementById('loading');
const commentsList = document.getElementById('comments-list');

// OCR 관련 DOM 요소
const imageInput = document.getElementById('image-input');
const imageUploadArea = document.getElementById('image-upload-area');
const uploadPlaceholder = document.getElementById('upload-placeholder');
const imagePreview = document.getElementById('image-preview');
const ocrResultSection = document.getElementById('ocr-result-section');
const ocrResult = document.getElementById('ocr-result');
const questionSection = document.getElementById('question-section');
const questionInput = document.getElementById('question-input');
const askAiBtn = document.getElementById('ask-ai-btn');
const aiAnswerSection = document.getElementById('ai-answer-section');
const aiAnswer = document.getElementById('ai-answer');
const translateSection = document.getElementById('translate-section');
const targetLangInput = document.getElementById('target-lang');
const translateImageBtn = document.getElementById('translate-image-btn');
const visionTranslateSection = document.getElementById('vision-translate-section');
const visionTranslate = document.getElementById('vision-translate');

// 예시 댓글 데이터
const exampleComments = [
    {
        id: 1,
        author: '김철수',
        time: '2024-01-15 14:30',
        content: '이 프로젝트 정말 유용해 보이네요! Spring AI를 활용한 자동 답변 시스템이 어떻게 작동하는지 궁금합니다.'
    },
    {
        id: 2,
        author: '이영희',
        time: '2024-01-15 15:45',
        content: 'Python 전처리와 Spring AI를 함께 사용하는 것이 인상적입니다. 실제로 어떤 전처리 과정을 거치나요?'
    },
    {
        id: 3,
        author: '박민수',
        time: '2024-01-15 16:20',
        content: '프론트엔드와 백엔드 통신이 잘 되는지, 그리고 API 응답 시간은 어느 정도인지 궁금합니다.'
    },
    {
        id: 4,
        author: '최지은',
        time: '2024-01-15 17:10',
        content: 'ChatGPT API를 사용할 때 비용이 많이 드나요? 그리고 다른 AI 모델도 사용할 수 있나요?'
    }
];

// 간단 전처리 (클라이언트 측)
async function preprocessContent(content) {
    // HTML 태그 제거
    let cleaned = content.replace(/<[^>]+>/g, '');
    // 연속된 공백 제거
    cleaned = cleaned.replace(/\s+/g, ' ').trim();

    return {
        cleaned_text: cleaned,
        word_count: cleaned ? cleaned.split(' ').length : 0
    };
}

// 답변 생성 함수 (/answer)
async function generateAnswer() {
    if (!contentInput) return;  // 방어 코드

    const content = contentInput.value.trim();

    if (!content) {
        alert('내용을 입력해주세요.');
        return;
    }

    // UI 업데이트
    if (generateBtn) generateBtn.disabled = true;
    if (loadingDiv) loadingDiv.classList.remove('hidden');
    if (answerOutput) {
        answerOutput.innerHTML = '<p class="placeholder">답변을 생성하는 중...</p>';
        answerOutput.classList.remove('has-content');
    }

    try {
        // 전처리 수행
        const preprocessedData = await preprocessContent(content);

        // API 요청
        const response = await fetch(`${API_BASE_URL}/answer`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
            },
            body: JSON.stringify({
                content: content,
                preprocessedData: JSON.stringify(preprocessedData)
            })
        });

        if (!response.ok) {
            throw new Error(`HTTP error! status: ${response.status}`);
        }

        const data = await response.json();

        // ⚠️ 백엔드 응답 구조 확인 필요
        // 예: { "answer": "..." } 라면 data.answer 사용
        const answerText = data.answer || data.reply || '답변을 생성할 수 없습니다.';

        if (answerOutput) {
            answerOutput.innerHTML = answerText;
            answerOutput.classList.add('has-content');
        }

    } catch (error) {
        console.error('Error (generateAnswer):', error);
        if (answerOutput) {
            answerOutput.innerHTML = `<p style="color: red;">오류가 발생했습니다: ${error.message}</p>`;
            answerOutput.classList.add('has-content');
        }
    } finally {
        if (generateBtn) generateBtn.disabled = false;
        if (loadingDiv) loadingDiv.classList.add('hidden');
    }
}

// 이벤트 리스너 (answer용)
if (generateBtn) {
    generateBtn.addEventListener('click', generateAnswer);
}

if (contentInput) {
    contentInput.addEventListener('keydown', (e) => {
        if (e.ctrlKey && e.key === 'Enter') {
            generateAnswer();
        }
    });
}

// HTML 이스케이프 함수
function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text == null ? '' : text;
    return div.innerHTML;
}

// 댓글 요소 생성
function createCommentElement(comment) {
    const commentDiv = document.createElement('div');
    commentDiv.className = 'comment-item';
    commentDiv.dataset.commentId = comment.id;

    commentDiv.innerHTML = `
        <div class="comment-header">
            <span class="comment-author">${escapeHtml(comment.author)}</span>
            <span class="comment-time">${escapeHtml(comment.time)}</span>
        </div>
        <div class="comment-content">${escapeHtml(comment.content)}</div>
        <div class="comment-actions">
            <button class="btn-reply" data-comment-id="${comment.id}">
                🤖 답변 달기
            </button>
        </div>
        <div class="reply-container" id="reply-${comment.id}"></div>
    `;

    // 답변 달기 버튼 이벤트
    const replyBtn = commentDiv.querySelector('.btn-reply');
    replyBtn.addEventListener('click', () => generateReply(comment.id, comment.content));

    return commentDiv;
}

// 댓글 목록 렌더링
function renderComments() {
    if (!commentsList) return;
    commentsList.innerHTML = '';
    exampleComments.forEach(comment => {
        const commentElement = createCommentElement(comment);
        commentsList.appendChild(commentElement);
    });
}

// 댓글 답변 생성 (/reply)
async function generateReply(commentId, commentContent) {
    console.log('답변 달기 버튼 클릭됨:', commentId, commentContent);

    const replyBtn = document.querySelector(`.btn-reply[data-comment-id="${commentId}"]`);
    const replyContainer = document.getElementById(`reply-${commentId}`);

    if (!replyBtn || !replyContainer) {
        console.error('요소를 찾을 수 없습니다:', { replyBtn, replyContainer });
        return;
    }

    // UI 업데이트
    replyBtn.disabled = true;
    replyBtn.innerHTML = '<span class="reply-loading"></span>생성 중...';
    replyContainer.innerHTML = `
        <div class="reply-result">
            <div class="reply-result-content">답변을 생성하는 중...</div>
        </div>
    `;

    try {
        console.log('API 요청 시작:', `${API_BASE_URL}/reply`);
        console.log('요청 데이터:', { comment: commentContent });

        // API 요청
        const response = await fetch(`${API_BASE_URL}/reply`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
            },
            body: JSON.stringify({
                comment: commentContent
            })
        });

        console.log('API 응답 상태:', response.status, response.statusText);

        if (!response.ok) {
            const errorText = await response.text();
            console.error('API 오류 응답:', errorText);
            throw new Error(`HTTP ${response.status}: ${errorText || response.statusText}`);
        }

        // 응답 텍스트를 먼저 읽어서 확인
        const responseText = await response.text();
        console.log('API 응답 원본 텍스트:', responseText);

        let data;
        try {
            data = JSON.parse(responseText);
            console.log('API 응답 파싱 완료:', data);
        } catch (parseError) {
            console.error('JSON 파싱 오류:', parseError);
            console.error('파싱 실패한 텍스트:', responseText);
            throw new Error('서버 응답을 파싱할 수 없습니다: ' + responseText.substring(0, 100));
        }

        // ⚠️ 백엔드 응답 구조 확인:
        // - { "reply": "..." } 이면 data.reply
        // - { "answer": "..." } 이면 data.answer
        const replyTextRaw = data.reply || data.answer || '';
        console.log(
            '표시할 답변 텍스트:',
            replyTextRaw.substring(0, Math.min(100, replyTextRaw.length))  // length() X
        );

        if (!replyTextRaw || replyTextRaw.trim().length === 0) {
            throw new Error('답변이 비어있습니다.');
        }

        // 답변 표시 (HTML 이스케이프)
        replyContainer.innerHTML = `
            <div class="reply-result">
                <div class="reply-result-header">
                    <span>🤖 AI 답변</span>
                </div>
                <div class="reply-result-content">${escapeHtml(replyTextRaw)}</div>
            </div>
        `;

        console.log('답변 표시 완료, 컨테이너:', replyContainer);
        console.log('컨테이너 innerHTML 길이:', replyContainer.innerHTML.length);

    } catch (error) {
        console.error('답변 달기 오류:', error);
        console.error('오류 상세:', {
            message: error.message,
            stack: error.stack,
            name: error.name
        });

        let errorMessage = error.message;
        if (error.message.includes('Failed to fetch') || error.message.includes('NetworkError')) {
            errorMessage = '백엔드 서버에 연결할 수 없습니다. 서버가 실행 중인지 확인해주세요.';
        }

        replyContainer.innerHTML = `
            <div class="reply-result">
                <div class="reply-result-content" style="color: red;">
                    <strong>오류가 발생했습니다:</strong><br>
                    ${escapeHtml(errorMessage)}<br>
                    <small style="color: #999;">브라우저 콘솔(F12)에서 자세한 오류를 확인할 수 있습니다.</small>
                </div>
            </div>
        `;
    } finally {
        replyBtn.disabled = false;
        replyBtn.innerHTML = '🤖 답변 달기';
    }
}

// 이미지 업로드 관련 함수들
let uploadedImageFile = null;
let ocrTextResult = '';
let visionTranslatedText = '';

// 이미지 입력 이벤트
if (imageInput) {
    imageInput.addEventListener('change', handleImageSelect);
}

// 이미지 업로드 영역 클릭
if (imageUploadArea) {
    imageUploadArea.addEventListener('click', () => {
        if (imageInput) imageInput.click();
    });

    // 드래그 앤 드롭
    imageUploadArea.addEventListener('dragover', (e) => {
        e.preventDefault();
        imageUploadArea.classList.add('dragover');
    });

    imageUploadArea.addEventListener('dragleave', () => {
        imageUploadArea.classList.remove('dragover');
    });

    imageUploadArea.addEventListener('drop', (e) => {
        e.preventDefault();
        imageUploadArea.classList.remove('dragover');
        const files = e.dataTransfer.files;
        if (files.length > 0 && files[0].type.startsWith('image/')) {
            handleImageFile(files[0]);
        }
    });
}

// 이미지 선택 처리
function handleImageSelect(e) {
    const file = e.target.files[0];
    if (file) {
        handleImageFile(file);
    }
}

// 이미지 파일 처리
function handleImageFile(file) {
    if (!file.type.startsWith('image/')) {
        alert('이미지 파일만 업로드 가능합니다.');
        return;
    }

    uploadedImageFile = file;

    // 이미지 미리보기
    const reader = new FileReader();
    reader.onload = (e) => {
        if (imagePreview) {
            imagePreview.src = e.target.result;
            imagePreview.classList.remove('hidden');
        }
        if (uploadPlaceholder) {
            uploadPlaceholder.classList.add('hidden');
        }
    };
    reader.readAsDataURL(file);

    // 자동으로 OCR 수행
    performOCR(file);
}

// OCR 수행
async function performOCR(imageFile) {
    if (!imageFile) return;

    // UI 업데이트
    if (ocrResultSection) {
        ocrResultSection.classList.remove('hidden');
    }
    if (ocrResult) {
        ocrResult.innerHTML = '<p style="color: #667eea;">OCR 처리 중...</p>';
    }
    if (questionSection) {
        questionSection.classList.add('hidden');
    }
    if (aiAnswerSection) {
        aiAnswerSection.classList.add('hidden');
    }
    if (translateSection) {
        translateSection.classList.add('hidden');
    }
    if (visionTranslateSection) {
        visionTranslateSection.classList.add('hidden');
    }
    visionTranslatedText = '';

    try {
        const formData = new FormData();
        formData.append('image', imageFile);
        formData.append('question', '이미지의 내용을 설명해주세요.'); // 기본 질문

        const response = await fetch(`${API_BASE_URL}/ocr-question`, {
            method: 'POST',
            body: formData
        });

        if (!response.ok) {
            const errorData = await response.json();
            throw new Error(errorData.error || `HTTP error! status: ${response.status}`);
        }

        const data = await response.json();

        if (data.success && data.ocr_text) {
            ocrTextResult = data.ocr_text;

            // OCR 결과 표시
            if (ocrResult) {
                ocrResult.innerHTML = `<p style="color: #333; font-weight: 600;">추출된 텍스트:</p><p style="color: #555;">${escapeHtml(ocrTextResult)}</p>`;
            }

            // 질문 섹션 표시
            if (questionSection) {
                questionSection.classList.remove('hidden');
            }
            // 이미지 번역 섹션 표시
            if (translateSection) {
                translateSection.classList.remove('hidden');
            }
        } else {
            // OCR 실패 또는 텍스트가 비어있음 - OpenAI 비전 번역으로 자동 폴백
            console.log('[OCR] OCR 실패 또는 텍스트 없음, OpenAI 비전 번역으로 폴백');
            if (ocrResult) {
                ocrResult.innerHTML = '<p style="color: orange;">OCR로 텍스트를 추출할 수 없어 OpenAI 비전 모델로 시도합니다...</p>';
            }
            await translateOriginalImage(true);
            return;
        }

    } catch (error) {
        console.error('OCR 오류:', error);
        // OCR 오류 발생 시에도 OpenAI 비전 번역으로 폴백
        if (ocrResult) {
            ocrResult.innerHTML = `<p style="color: orange;">OCR 처리 중 오류 발생: ${escapeHtml(error.message)}<br>OpenAI 비전 모델로 시도합니다...</p>`;
        }
        // 자동 폴백
        try {
            await translateOriginalImage(true);
        } catch (fallbackError) {
            console.error('비전 번역 폴백도 실패:', fallbackError);
            if (ocrResult) {
                ocrResult.innerHTML = `<p style="color: red;">OCR 및 비전 번역 모두 실패했습니다: ${escapeHtml(fallbackError.message)}</p>`;
            }
        }
    }
}

// AI에게 질문하기
async function askAI() {
    // OCR 텍스트와 비전 번역 텍스트 모두 수집
    const hasOcrText = ocrTextResult && ocrTextResult.trim().length > 0;
    const hasVisionText = visionTranslatedText && visionTranslatedText.trim().length > 0;
    
    console.log('[AI 질문] OCR 텍스트 있음:', hasOcrText);
    console.log('[AI 질문] 비전 번역 텍스트 있음:', hasVisionText);
    console.log('[AI 질문] OCR 텍스트:', ocrTextResult ? ocrTextResult.substring(0, 50) + '...' : '없음');
    console.log('[AI 질문] 비전 번역 텍스트:', visionTranslatedText ? visionTranslatedText.substring(0, 50) + '...' : '없음');
    
    if (!hasOcrText && !hasVisionText) {
        alert('먼저 이미지를 업로드하고 OCR/번역을 완료해주세요.');
        return;
    }

    const question = questionInput ? questionInput.value.trim() : '';
    const finalQuestion = question || '이 이미지의 내용을 설명해주세요.';

    // UI 업데이트
    if (askAiBtn) askAiBtn.disabled = true;
    if (aiAnswerSection) {
        aiAnswerSection.classList.remove('hidden');
    }
    if (aiAnswer) {
        aiAnswer.innerHTML = '<p style="color: #667eea;">AI가 답변을 생성하는 중...</p>';
    }

    try {
        // OCR 텍스트와 비전 번역 텍스트를 모두 포함한 질문 생성
        let contentForQuestion = '';
        if (hasOcrText && hasVisionText) {
            contentForQuestion = `[Tesseract OCR 결과]\n${ocrTextResult}\n\n[OpenAI 비전 모델 결과]\n${visionTranslatedText}`;
        } else if (hasOcrText) {
            contentForQuestion = ocrTextResult;
        } else if (hasVisionText) {
            contentForQuestion = visionTranslatedText;
        }

        // 이미지가 있으면 이미지와 함께 전송, 없으면 텍스트만 전송
        if (uploadedImageFile) {
            const formData = new FormData();
            formData.append('image', uploadedImageFile);
            formData.append('question', `${finalQuestion}\n\n다음은 이미지에서 추출한 텍스트입니다:\n${contentForQuestion}`);

            const response = await fetch(`${API_BASE_URL}/ocr-question`, {
                method: 'POST',
                body: formData
            });

            if (!response.ok) {
                const errorData = await response.json();
                throw new Error(errorData.error || `HTTP error! status: ${response.status}`);
            }

            const data = await response.json();

            if (data.success && data.answer) {
                // AI 답변 표시
                if (aiAnswer) {
                    const sourceInfo = hasOcrText && hasVisionText ? ' (Tesseract OCR + OpenAI 비전)' : 
                                      hasOcrText ? ' (Tesseract OCR)' : ' (OpenAI 비전)';
                    aiAnswer.innerHTML = `
                        <p style="color: #333; font-weight: 600;">질문${sourceInfo}:</p>
                        <p style="color: #555; margin-bottom: 15px;">${escapeHtml(finalQuestion)}</p>
                        <p style="color: #333; font-weight: 600;">답변:</p>
                        <p style="color: #333; line-height: 1.8;">${escapeHtml(data.answer)}</p>
                    `;
                }
            } else {
                throw new Error(data.error || 'AI 답변 생성에 실패했습니다.');
            }
        } else {
            // 이미지가 없으면 텍스트만으로 질의응답
            await askAIWithContent(contentForQuestion, finalQuestion);
        }

    } catch (error) {
        console.error('AI 질의응답 오류:', error);
        if (aiAnswer) {
            aiAnswer.innerHTML = `<p style="color: red;">오류가 발생했습니다: ${escapeHtml(error.message)}</p>`;
        }
    } finally {
        if (askAiBtn) askAiBtn.disabled = false;
    }
}

// 텍스트를 직접 전달해 답변 생성 (OCR 실패 후 비전 번역 결과 사용)
async function askAIWithContent(content, questionOverride) {
    const finalQuestion = questionOverride || '이 이미지의 내용을 설명해주세요.';

    // UI 업데이트
    if (aiAnswerSection) {
        aiAnswerSection.classList.remove('hidden');
    }
    if (aiAnswer) {
        aiAnswer.innerHTML = '<p style="color: #667eea;">AI가 답변을 생성하는 중...</p>';
    }

    try {
        const response = await fetch(`${API_BASE_URL}/answer`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ content })
        });

        if (!response.ok) {
            const errorData = await response.json();
            throw new Error(errorData.error || `HTTP error! status: ${response.status}`);
        }

        const data = await response.json();
        if (data.answer) {
            if (aiAnswer) {
                aiAnswer.innerHTML = `
                    <p style="color: #333; font-weight: 600;">질문:</p>
                    <p style="color: #555; margin-bottom: 15px;">${escapeHtml(finalQuestion)}</p>
                    <p style="color: #333; font-weight: 600;">답변:</p>
                    <p style="color: #333; line-height: 1.8;">${escapeHtml(data.answer)}</p>
                `;
            }
        } else {
            throw new Error(data.error || 'AI 답변 생성에 실패했습니다.');
        }
    } catch (error) {
        console.error('AI 답변 생성 오류:', error);
        if (aiAnswer) {
            aiAnswer.innerHTML = `<p style="color: red;">오류가 발생했습니다: ${escapeHtml(error.message)}</p>`;
        }
    }
}

// 이미지 원본을 OpenAI 비전 모델에 전달해 번역
async function translateOriginalImage(autoAsk = false) {
    if (!uploadedImageFile) {
        alert('먼저 이미지를 업로드하세요.');
        return;
    }

    const targetLang = targetLangInput ? (targetLangInput.value.trim() || 'ko') : 'ko';

    // UI 업데이트
    if (translateImageBtn) translateImageBtn.disabled = true;
    if (visionTranslateSection) visionTranslateSection.classList.remove('hidden');
    if (visionTranslate) {
        visionTranslate.innerHTML = '<p style="color: #667eea;">이미지 번역 중...</p>';
    }

    try {
        const formData = new FormData();
        formData.append('image', uploadedImageFile);
        formData.append('targetLang', targetLang);

        const response = await fetch(`${API_BASE_URL}/image-translate`, {
            method: 'POST',
            body: formData
        });

        if (!response.ok) {
            const errorData = await response.json();
            throw new Error(errorData.error || `HTTP error! status: ${response.status}`);
        }

        const data = await response.json();

        if (data.success && data.translated_text) {
            visionTranslatedText = data.translated_text;
            console.log('[번역] 비전 번역 결과 저장:', visionTranslatedText.substring(0, 100) + '...');
            
            // OCR 결과 섹션에도 비전 번역 결과 표시 (OCR 실패 시)
            if (autoAsk && ocrResult) {
                ocrResult.innerHTML = `
                    <p style="color: #333; font-weight: 600;">⚠️ Tesseract OCR 실패 → OpenAI 비전 모델로 추출한 텍스트:</p>
                    <p style="color: #555; margin-top: 10px;">${escapeHtml(data.translated_text)}</p>
                `;
            }
            
            // 비전 번역 섹션 표시
            if (visionTranslate) {
                visionTranslate.innerHTML = `
                    <p style="color: #333; font-weight: 600;">목표 언어 (${escapeHtml(targetLang)}):</p>
                    <p style="color: #333; line-height: 1.8;">${escapeHtml(data.translated_text)}</p>
                `;
            }
            
            // 질문 섹션 항상 표시 (번역 완료 후 AI 질의응답 가능하도록)
            if (questionSection) {
                questionSection.classList.remove('hidden');
                console.log('[번역] 질문 섹션 표시됨');
            }
            
            // 번역 결과로 바로 답변 생성 (OCR 실패 시 자동 흐름)
            if (autoAsk) {
                const question = questionInput ? questionInput.value.trim() : '';
                await askAIWithContent(data.translated_text, question || `이미지 번역 내용(${targetLang})에 대해 설명해줘.`);
            }
        } else {
            throw new Error(data.error || '이미지 번역에 실패했습니다.');
        }
    } catch (error) {
        console.error('이미지 번역 오류:', error);
        if (visionTranslate) {
            visionTranslate.innerHTML = `<p style="color: red;">오류가 발생했습니다: ${escapeHtml(error.message)}</p>`;
        }
    } finally {
        if (translateImageBtn) translateImageBtn.disabled = false;
    }
}

// 이미지 번역 버튼 이벤트
if (translateImageBtn) {
    translateImageBtn.addEventListener('click', translateOriginalImage);
}

// AI 질문 버튼 이벤트
if (askAiBtn) {
    askAiBtn.addEventListener('click', askAI);
}

if (questionInput) {
    questionInput.addEventListener('keydown', (e) => {
        if (e.ctrlKey && e.key === 'Enter') {
            askAI();
        }
    });
}

// 페이지 로드 시 초기화
window.addEventListener('load', async () => {
    // 댓글 목록 렌더링
    renderComments();

    // API 연결 확인
    try {
        const response = await fetch(`${API_BASE_URL}/health`);
        if (response.ok) {
            console.log('API 연결 성공');
        }
    } catch (error) {
        console.warn('API 연결 실패:', error);
        // answerOutput이 있는 페이지에서만 표시
        if (answerOutput) {
            answerOutput.innerHTML =
                '<p style="color: orange;">백엔드 서버에 연결할 수 없습니다. 서버가 실행 중인지 확인해주세요.</p>';
        }
    }
});
