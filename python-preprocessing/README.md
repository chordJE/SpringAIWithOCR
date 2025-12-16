# Python Preprocessing 가이드

## 가상환경 설정 방법

### 1. 가상환경 생성 (권장)

```bash
cd python-preprocessing
python -m venv venv
```

### 2. 가상환경 활성화

**Windows:**
```bash
venv\Scripts\activate
```

**Linux/Mac:**
```bash
source venv/bin/activate
```

### 3. 패키지 설치

```bash
pip install -r requirements.txt
```

### 4. Tesseract OCR 설치 및 Backend 연결

#### 4-1. Windows에서 Tesseract 설치

1. 아래 링크에서 Windows용 Tesseract 설치 파일 다운로드  
   - https://github.com/UB-Mannheim/tesseract/wiki
2. 설치 시 **기본 경로** 그대로 두는 것을 추천합니다. (예: `C:\Program Files\Tesseract-OCR\`)
3. 설치가 끝나면 `tesseract.exe`가 다음 위치에 생깁니다.
   - 예: `C:\Program Files\Tesseract-OCR\tesseract.exe`

#### 4-2. Backend와 Tesseract 경로 연결

Backend는 `application.properties`에 설정된 경로를 사용해 Tesseract를 실행합니다.

1. `backend/src/main/resources/application.properties` 파일에서 아래 설정을 확인/수정합니다.

```properties
# Tesseract 설정 (설치 경로에 맞게 수정)
tesseract.cmd=C:/Program Files/Tesseract-OCR/tesseract.exe
```

- 설치 경로가 다르면 `tesseract.cmd=` 뒤의 경로만 내 PC에 맞게 변경합니다.
- Windows에서는 `C:/...` 또는 `C:\\...` 모두 사용 가능합니다.

2. 설정을 저장한 후, Backend를 다시 실행합니다.

```bash
cd backend
.\gradlew bootRun
```

#### 4-3. (선택) PATH/환경변수로 설정하는 방법

전역으로 Tesseract를 쓰고 싶다면, 다음 중 하나를 추가로 해도 됩니다.

- **PATH에 추가**: Tesseract 설치 경로(`C:\Program Files\Tesseract-OCR\`)를 시스템 PATH에 추가
- **환경변수 설정**: `TESSERACT_CMD` 환경변수에 `tesseract.exe` 전체 경로를 설정

이 프로젝트에서는 `application.properties`의 `tesseract.cmd` 설정만으로도 동작합니다.

## 자동 가상환경 감지

Backend 코드는 자동으로 가상환경을 감지합니다:

1. **가상환경이 있는 경우**: `venv` 폴더의 Python을 자동으로 사용
2. **가상환경이 없는 경우**: 시스템에 설치된 Python을 사용

따라서 가상환경을 생성하면 별도 설정 없이 자동으로 사용됩니다.

## 테스트

```bash
# 가상환경 활성화 후
python ocr.py test_image.png
python preprocess.py "테스트 텍스트"
```

## 전체 흐름 정리

1. Python 가상환경 생성 및 라이브러리 설치
2. Windows에 Tesseract 설치
3. `backend/src/main/resources/application.properties`의 `tesseract.cmd`를 내 PC의 `tesseract.exe` 경로로 설정
4. Backend 실행 (`.\gradlew bootRun`)
5. Frontend에서 이미지 업로드 → Python(OpenCV + Tesseract)으로 OCR → Backend에서 OpenAI로 질의응답 진행

