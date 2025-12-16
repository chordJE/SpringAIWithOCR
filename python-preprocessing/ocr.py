#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
OCR 스크립트
OpenCV와 Tesseract를 이용하여 이미지에서 텍스트를 추출합니다.
"""

import cv2
import pytesseract
import json
import sys
import os
import shutil
from typing import Dict


# Tesseract 실행 파일 자동 감지
def detect_tesseract_cmd() -> str:
    """
    Tesseract 실행 파일 경로를 자동으로 찾습니다.
    여러 경로를 순차적으로 확인합니다.
    """
    # 1) 환경 변수 우선 확인
    env_cmd = os.environ.get("TESSERACT_CMD")
    if env_cmd and os.path.exists(env_cmd):
        pytesseract.pytesseract.tesseract_cmd = env_cmd
        print(f"[Tesseract] 환경변수에서 발견: {env_cmd}", file=sys.stderr)
        return env_cmd

    # 2) PATH 내 tesseract 검색 (가장 일반적)
    which_path = shutil.which("tesseract")
    if which_path:
        pytesseract.pytesseract.tesseract_cmd = which_path
        print(f"[Tesseract] PATH에서 발견: {which_path}", file=sys.stderr)
        return which_path
    
    # 2-1) 가상환경 내에서도 확인 (현재 스크립트 위치 기준)
    script_dir = os.path.dirname(os.path.abspath(__file__))
    venv_paths = [
        os.path.join(script_dir, "venv", "Scripts", "tesseract.exe"),  # Windows venv
        os.path.join(script_dir, "venv", "bin", "tesseract"),  # Linux/Mac venv
        os.path.join(script_dir, ".venv", "Scripts", "tesseract.exe"),  # Windows .venv
        os.path.join(script_dir, ".venv", "bin", "tesseract"),  # Linux/Mac .venv
    ]
    for venv_path in venv_paths:
        if os.path.exists(venv_path):
            pytesseract.pytesseract.tesseract_cmd = venv_path
            print(f"[Tesseract] 가상환경에서 발견: {venv_path}", file=sys.stderr)
            return venv_path

    # 3) Windows 기본 설치 경로들
    if sys.platform == 'win32':
        windows_paths = [
            r"C:\Program Files\Tesseract-OCR\tesseract.exe",
            r"C:\Program Files (x86)\Tesseract-OCR\tesseract.exe",
            r"C:\Tesseract-OCR\tesseract.exe",
            os.path.join(os.environ.get("LOCALAPPDATA", ""), r"Programs\Tesseract-OCR\tesseract.exe"),
            os.path.join(os.environ.get("PROGRAMFILES", ""), r"Tesseract-OCR\tesseract.exe"),
            os.path.join(os.environ.get("PROGRAMFILES(X86)", ""), r"Tesseract-OCR\tesseract.exe"),
        ]
        
        # 사용자 프로필 경로도 확인
        user_profile = os.environ.get("USERPROFILE", "")
        if user_profile:
            windows_paths.extend([
                os.path.join(user_profile, r"AppData\Local\Programs\Tesseract-OCR\tesseract.exe"),
                os.path.join(user_profile, r"Tesseract-OCR\tesseract.exe"),
            ])
        
        for path in windows_paths:
            if path and os.path.exists(path):
                pytesseract.pytesseract.tesseract_cmd = path
                print(f"[Tesseract] 기본 경로에서 발견: {path}", file=sys.stderr)
                return path
        
        # 4) 레지스트리에서 설치 경로 확인 (Windows)
        try:
            import winreg
            reg_paths = [
                (winreg.HKEY_LOCAL_MACHINE, r"SOFTWARE\Tesseract-OCR"),
                (winreg.HKEY_LOCAL_MACHINE, r"SOFTWARE\WOW6432Node\Tesseract-OCR"),
                (winreg.HKEY_CURRENT_USER, r"SOFTWARE\Tesseract-OCR"),
            ]
            
            for hkey, subkey in reg_paths:
                try:
                    with winreg.OpenKey(hkey, subkey) as key:
                        install_path = winreg.QueryValueEx(key, "InstallPath")[0]
                        tesseract_exe = os.path.join(install_path, "tesseract.exe")
                        if os.path.exists(tesseract_exe):
                            pytesseract.pytesseract.tesseract_cmd = tesseract_exe
                            print(f"[Tesseract] 레지스트리에서 발견: {tesseract_exe}", file=sys.stderr)
                            return tesseract_exe
                except (FileNotFoundError, OSError):
                    continue
        except ImportError:
            # winreg 모듈이 없는 경우 (비Windows 환경)
            pass
        except Exception as e:
            print(f"[Tesseract] 레지스트리 검색 중 오류: {e}", file=sys.stderr)

    # 5) Linux/Mac 경로들
    else:
        unix_paths = [
            "/usr/bin/tesseract",
            "/usr/local/bin/tesseract",
            "/opt/homebrew/bin/tesseract",  # macOS Apple Silicon
            os.path.expanduser("~/bin/tesseract"),
        ]
        for path in unix_paths:
            if os.path.exists(path):
                pytesseract.pytesseract.tesseract_cmd = path
                print(f"[Tesseract] 기본 경로에서 발견: {path}", file=sys.stderr)
                return path

    # 찾지 못함
    print("[Tesseract] Tesseract를 찾을 수 없습니다. 수동으로 경로를 설정해주세요.", file=sys.stderr)
    return ""


TESSERACT_CMD_USED = detect_tesseract_cmd()


def preprocess_image(image_path: str) -> cv2.Mat:
    """이미지 전처리 (OCR 정확도 향상)"""
    # 이미지 읽기
    img = cv2.imread(image_path)
    
    if img is None:
        raise ValueError(f"이미지를 읽을 수 없습니다: {image_path}")
    
    # 그레이스케일 변환
    gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    
    # 노이즈 제거
    denoised = cv2.fastNlMeansDenoising(gray, None, 10, 7, 21)
    
    # 이진화 (Thresholding)
    _, binary = cv2.threshold(denoised, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
    
    # 모폴로지 연산 (작은 노이즈 제거)
    kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (3, 3))
    processed = cv2.morphologyEx(binary, cv2.MORPH_CLOSE, kernel)
    
    return processed


def perform_ocr(image_path: str, lang: str = 'kor+eng') -> Dict:
    """
    이미지에서 텍스트 추출
    
    Args:
        image_path: 이미지 파일 경로
        lang: OCR 언어 (기본값: 'kor+eng' - 한국어+영어)
    
    Returns:
        OCR 결과 딕셔너리
    """
    if not os.path.exists(image_path):
        return {
            "success": False,
            "error": f"이미지 파일을 찾을 수 없습니다: {image_path}",
            "text": "",
            "confidence": 0.0
        }
    
    # Tesseract 실행 파일 확인 및 재시도
    tesseract_cmd = TESSERACT_CMD_USED
    if not tesseract_cmd or not os.path.exists(tesseract_cmd):
        # 다시 한 번 자동 감지 시도
        tesseract_cmd = detect_tesseract_cmd()
        if tesseract_cmd:
            pytesseract.pytesseract.tesseract_cmd = tesseract_cmd
    
    # 최종 확인
    if not tesseract_cmd or not os.path.exists(tesseract_cmd):
        error_msg = (
            "Tesseract를 찾을 수 없습니다.\n"
            "다음 중 하나를 시도해주세요:\n"
            "1. Tesseract 설치: https://github.com/UB-Mannheim/tesseract/wiki\n"
            "2. 환경변수 TESSERACT_CMD 설정\n"
            "3. Tesseract를 PATH에 추가"
        )
        return {
            "success": False,
            "error": error_msg,
            "text": "",
            "confidence": 0.0
        }

    try:
        # 이미지 전처리
        processed_img = preprocess_image(image_path)
        
        # Tesseract OCR 수행
        # 한국어와 영어를 함께 인식하도록 설정
        custom_config = r'--oem 3 --psm 6'
        ocr_data = pytesseract.image_to_data(processed_img, lang=lang, config=custom_config, output_type=pytesseract.Output.DICT)
        
        # 텍스트 추출
        text_parts = []
        confidences = []
        
        for i in range(len(ocr_data['text'])):
            text = ocr_data['text'][i].strip()
            conf = float(ocr_data['conf'][i])
            
            if text and conf > 0:
                text_parts.append(text)
                confidences.append(conf)
        
        # 전체 텍스트 합치기
        full_text = ' '.join(text_parts)
        
        # 평균 신뢰도 계산
        avg_confidence = sum(confidences) / len(confidences) if confidences else 0.0
        
        return {
            "success": True,
            "text": full_text,
            "confidence": round(avg_confidence, 2),
            "word_count": len(text_parts),
            "language": lang
        }
        
    except Exception as e:
        return {
            "success": False,
            "error": f"OCR 처리 중 오류 발생: {str(e)}",
            "text": "",
            "confidence": 0.0
        }


def main():
    """메인 함수"""
    # Windows에서 한글 출력을 위한 인코딩 설정
    if sys.platform == 'win32':
        import io
        sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
        sys.stderr = io.TextIOWrapper(sys.stderr.buffer, encoding='utf-8')
    
    if len(sys.argv) < 2:
        result = {
            "success": False,
            "error": "사용법: python ocr.py <이미지_경로> [언어]",
            "text": "",
            "confidence": 0.0
        }
        print(json.dumps(result, ensure_ascii=False, indent=2))
        sys.exit(1)
    
    image_path = sys.argv[1]
    lang = sys.argv[2] if len(sys.argv) > 2 else 'kor+eng'
    
    # 경로 정규화 (os.path.normpath 사용)
    image_path = os.path.normpath(image_path)
    
    # 파일 존재 여부 확인
    if not os.path.exists(image_path):
        result = {
            "success": False,
            "error": f"이미지 파일을 찾을 수 없습니다: {image_path}",
            "text": "",
            "confidence": 0.0
        }
        print(json.dumps(result, ensure_ascii=False, indent=2))
        sys.exit(1)
    
    # 파일 크기 확인
    file_size = os.path.getsize(image_path)
    if file_size == 0:
        result = {
            "success": False,
            "error": f"이미지 파일이 비어있습니다: {image_path}",
            "text": "",
            "confidence": 0.0
        }
        print(json.dumps(result, ensure_ascii=False, indent=2))
        sys.exit(1)
    
    # OCR 수행
    result = perform_ocr(image_path, lang)
    
    # JSON 형식으로 출력
    json_output = json.dumps(result, ensure_ascii=False, indent=2)
    print(json_output)
    sys.stdout.flush()


if __name__ == "__main__":
    main()

