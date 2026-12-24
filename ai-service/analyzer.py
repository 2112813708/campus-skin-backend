# -*- coding: utf-8 -*-
"""基于 OpenCV 人脸检测与图像特征的免费本地肤质分析。

方案说明：
1. 使用 OpenCV Haar 级联分类器检测人脸（本地运行、无需联网、无需付费）。
2. 在人脸区域内选取额头、面颊、T区、眼下等 ROI，统计颜色与纹理特征。
3. 输出肤质类型、综合评分以及出油/水分/敏感/痘痘/泛红/毛孔/黑眼圈指数。
"""

import math
from pathlib import Path
import numpy as np
import cv2


YUNET_MODEL = Path(__file__).resolve().parent / "models" / "face_detection_yunet_2023mar.onnx"


def _clamp(value, low=0, high=100):
    return max(low, min(high, int(round(float(value)))))


def _detect_faces(bgr):
    height, width = bgr.shape[:2]
    if YUNET_MODEL.exists():
        try:
            detector = cv2.FaceDetectorYN.create(
                str(YUNET_MODEL),
                "",
                (width, height),
                score_threshold=0.75,
                nms_threshold=0.3,
                top_k=5000,
            )
            detector.setInputSize((width, height))
            _, detections = detector.detect(bgr)
            if detections is not None and len(detections) > 0:
                faces = []
                for item in detections:
                    x, y, w, h = item[:4].astype(int)
                    if w > 0 and h > 0:
                        faces.append((x, y, w, h))
                if faces:
                    return faces, "opencv-yunet"
        except Exception:
            # YuNet 不可用时保留 Haar 兜底，避免服务不可用。
            pass

    gray = cv2.cvtColor(bgr, cv2.COLOR_BGR2GRAY)
    gray = cv2.equalizeHist(gray)
    cascade = cv2.CascadeClassifier(
        cv2.data.haarcascades + "haarcascade_frontalface_default.xml"
    )
    faces = cascade.detectMultiScale(gray, scaleFactor=1.1, minNeighbors=5, minSize=(100, 100))
    return list(faces), "opencv-haar"


def _image_quality(bgr, x, y, w, h, face_count):
    height, width = bgr.shape[:2]
    gray = cv2.cvtColor(bgr, cv2.COLOR_BGR2GRAY)
    brightness = float(gray.mean())
    blur = float(cv2.Laplacian(gray, cv2.CV_64F).var())
    face_ratio = float((w * h) / max(1, width * height))
    warnings = []
    score = 100.0

    if brightness < 65:
        warnings.append("图片整体偏暗，建议在自然光下重拍")
        score -= min(30, (65 - brightness) * 0.6)
    elif brightness > 205:
        warnings.append("图片可能过曝，建议避免强光直射")
        score -= min(20, (brightness - 205) * 0.5)

    if blur < 55:
        warnings.append("图片清晰度偏低，请保持手机稳定")
        score -= min(35, (55 - blur) * 0.45)

    if face_ratio < 0.08:
        warnings.append("人脸在画面中较小，建议靠近并正对镜头")
        score -= 18

    if face_count > 1:
        warnings.append("检测到多张人脸，当前只分析面积最大的人脸")
        score -= 8

    return {
        "quality_score": _clamp(score),
        "brightness": round(brightness, 2),
        "blur_variance": round(blur, 2),
        "face_ratio": round(face_ratio, 4),
        "face_count": face_count,
        "warnings": warnings,
    }


def _crop(bgr, x, y, w, h, dx1, dy1, dx2, dy2):
    height, width = bgr.shape[:2]
    x1 = max(0, int(x + w * dx1))
    x2 = min(width, int(x + w * dx2))
    y1 = max(0, int(y + h * dy1))
    y2 = min(height, int(y + h * dy2))
    if x2 <= x1 or y2 <= y1:
        return None
    return bgr[y1:y2, x1:x2]


def _roi_features(bgr_roi):
    if bgr_roi is None or bgr_roi.size == 0:
        return None
    lab = cv2.cvtColor(bgr_roi, cv2.COLOR_BGR2LAB)
    hsv = cv2.cvtColor(bgr_roi, cv2.COLOR_BGR2HSV)
    l_channel = lab[:, :, 0].astype(np.float32)
    a_channel = lab[:, :, 1].astype(np.float32)
    s_channel = hsv[:, :, 1].astype(np.float32)
    v_channel = hsv[:, :, 2].astype(np.float32)
    gray = cv2.cvtColor(bgr_roi, cv2.COLOR_BGR2GRAY).astype(np.float32)
    laplacian = cv2.Laplacian(gray, cv2.CV_32F)
    return {
        "l_mean": float(l_channel.mean()),
        "l_std": float(l_channel.std()),
        "a_mean": float(a_channel.mean()),
        "a_std": float(a_channel.std()),
        "s_mean": float(s_channel.mean()),
        "s_std": float(s_channel.std()),
        "v_mean": float(v_channel.mean()),
        "laplacian_var": float(laplacian.var()),
        "pixels": int(gray.size),
    }


def _merge_features(left, right, forehead=None):
    keys = ["l_mean", "l_std", "a_mean", "a_std", "s_mean", "s_std", "v_mean", "laplacian_var"]
    result = {}
    for key in keys:
        values = []
        if left is not None:
            values.append(left[key])
        if right is not None:
            values.append(right[key])
        if forehead is not None:
            values.append(forehead[key])
        result[key] = float(np.mean(values)) if values else 0.0
    result["pixels"] = int(max((left or {}).get("pixels", 0), (right or {}).get("pixels", 0)))
    return result


def _red_patch_ratio(bgr_roi):
    if bgr_roi is None or bgr_roi.size == 0:
        return 0.0
    lab = cv2.cvtColor(bgr_roi, cv2.COLOR_BGR2LAB)
    a = lab[:, :, 1].astype(np.float32)
    # 肤色 a 通道通常在 120~145，明显高于 148 才视为泛红区域
    return float(np.mean(a > 148))


def _acne_score(bgr_roi):
    if bgr_roi is None or bgr_roi.size == 0:
        return 0
    hsv = cv2.cvtColor(bgr_roi, cv2.COLOR_BGR2HSV)
    red_mask = cv2.inRange(hsv, (0, 60, 60), (12, 255, 255)) | cv2.inRange(hsv, (168, 60, 60), (180, 255, 255))
    dark_mask = cv2.inRange(cv2.cvtColor(bgr_roi, cv2.COLOR_BGR2GRAY), 0, 70)
    mask = cv2.bitwise_or(red_mask, dark_mask)
    kernel = np.ones((5, 5), np.uint8)
    mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, kernel)
    contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    meaningful = [c for c in contours if 8 <= cv2.contourArea(c) <= 3000]
    ratio = float(sum(cv2.contourArea(c) for c in meaningful) / max(1, bgr_roi.shape[0] * bgr_roi.shape[1]))
    count_score = min(100, len(meaningful) * 6)
    area_score = min(100, ratio * 1800)
    return _clamp(count_score * 0.55 + area_score * 0.45)


def _dark_circle_score(bgr_face, x, y, w, h):
    under_eye = _crop(bgr_face, x, y, w, h, 0.12, 0.42, 0.88, 0.58)
    cheek = _crop(bgr_face, x, y, w, h, 0.10, 0.45, 0.90, 0.78)
    if under_eye is None or cheek is None:
        return 30
    under_gray = cv2.cvtColor(under_eye, cv2.COLOR_BGR2GRAY).mean()
    cheek_gray = cv2.cvtColor(cheek, cv2.COLOR_BGR2GRAY).mean()
    if cheek_gray <= 1:
        return 30
    diff = max(0.0, (cheek_gray - under_gray) / cheek_gray)
    return _clamp(diff * 420)


def analyze_face_bytes(image_bytes):
    if not image_bytes:
        return {"face_detected": False, "message": "空图片"}
    data = np.frombuffer(image_bytes, dtype=np.uint8)
    bgr = cv2.imdecode(data, cv2.IMREAD_COLOR)
    if bgr is None:
        return {"face_detected": False, "message": "图片无法解码"}
    return analyze(bgr)


def analyze(bgr):
    height, width = bgr.shape[:2]
    if min(height, width) < 100:
        return {"face_detected": False, "message": "图片分辨率过低"}

    faces, detector = _detect_faces(bgr)
    if len(faces) == 0:
        return {"face_detected": False, "message": "未检测到人脸"}

    x, y, w, h = max(faces, key=lambda face: face[2] * face[3])
    quality = _image_quality(bgr, x, y, w, h, len(faces))
    forehead = _crop(bgr, x, y, w, h, 0.18, 0.06, 0.82, 0.30)
    left_cheek = _crop(bgr, x, y, w, h, 0.08, 0.42, 0.40, 0.78)
    right_cheek = _crop(bgr, x, y, w, h, 0.60, 0.42, 0.92, 0.78)
    t_zone = _crop(bgr, x, y, w, h, 0.25, 0.12, 0.75, 0.58)

    forehead_f = _roi_features(forehead)
    left_f = _roi_features(left_cheek)
    right_f = _roi_features(right_cheek)
    t_f = _roi_features(t_zone)
    if t_f is None or (left_f is None and right_f is None):
        return {"face_detected": False, "message": "人脸区域过小"}

    skin_f = _merge_features(left_f, right_f, forehead_f)
    laplacian_norm = min(100, skin_f["laplacian_var"] / 400.0 * 100)
    std_norm = min(100, skin_f["l_std"] / 45.0 * 100)
    brightness_norm = min(100, max(0, (skin_f["l_mean"] - 70) / 80.0 * 100))

    # 出油：T区饱和度 + 高光占比
    specular = 0.0
    if t_f is not None:
        hsv = cv2.cvtColor(t_zone, cv2.COLOR_BGR2HSV)
        specular = float(np.mean(hsv[:, :, 2] > 215))
    oil_score = _clamp(t_f["s_mean"] * 1.05 + specular * 70)

    # 水分：纹理越平滑、肤色越均匀、亮度适中，水分分越高
    moisture_score = _clamp(105 - laplacian_norm * 0.35 - std_norm * 0.25 + brightness_norm * 0.15)

    redness_ratio = _red_patch_ratio(left_cheek) + _red_patch_ratio(right_cheek)
    sensitivity_score = _clamp((skin_f["a_mean"] - 120) * 1.6 + redness_ratio * 120)
    redness_score = _clamp((skin_f["a_mean"] - 120) * 2.0 + redness_ratio * 160)

    acne_score = max(_acne_score(left_cheek), _acne_score(right_cheek))
    pores_score = _clamp(laplacian_norm * 0.55 + std_norm * 0.45)
    dark_circle_score = _dark_circle_score(bgr, x, y, w, h)

    if sensitivity_score >= 60:
        skin_type = "敏感性"
    elif oil_score >= 60:
        skin_type = "油性"
    elif moisture_score < 45 and oil_score < 45:
        skin_type = "干性"
    elif moisture_score >= 65:
        skin_type = "中性"
    else:
        skin_type = "混合性"

    penalty = (
        max(0, oil_score - 45) * 0.45
        + max(0, 55 - moisture_score) * 0.45
        + sensitivity_score * 0.20
        + acne_score * 0.18
        + redness_score * 0.12
        + pores_score * 0.18
        + dark_circle_score * 0.12
    )
    skin_score = _clamp(100 - penalty, 25, 99)

    advice = []
    if oil_score >= 55:
        advice.append("T区出油较明显，建议使用控油洁面和清爽型水乳，注意分区护理")
    elif oil_score <= 35:
        advice.append("皮肤出油较少，日常清洁后应及时补充保湿产品")

    if moisture_score < 45:
        advice.append("皮肤水分偏低，建议加强补水，可使用保湿精华和面霜锁水")
    elif moisture_score >= 70:
        advice.append("皮肤水分状态良好，继续保持规律补水")

    if sensitivity_score >= 50:
        advice.append("皮肤敏感风险较高，建议选择温和、无酒精配方，先做局部测试")
    if acne_score >= 45:
        advice.append("检测到较多痘印或痘痘迹象，避免手部挤压，建议配合祛痘修护类产品")
    if redness_score >= 45:
        advice.append("面颊泛红较明显，注意防晒并选择舒缓修护类产品")
    if pores_score >= 50:
        advice.append("毛孔纹理偏明显，建议定期温和清洁并配合收敛毛孔护理")
    if dark_circle_score >= 45:
        advice.append("眼下肤色较暗沉，建议保证睡眠并使用眼部护理产品")
    if not advice:
        advice.append("当前肤质状态良好，坚持温和清洁、保湿和防晒即可")
    advice.append("检测结果仅供护肤参考，严重皮肤问题请及时就医")

    return {
        "face_detected": True,
        "detector": detector,
        "image_quality": quality,
        "quality_warnings": quality["warnings"],
        "score_version": "heuristic-v2",
        "skin_type": skin_type,
        "skin_score": skin_score,
        "oil_score": oil_score,
        "moisture_score": moisture_score,
        "sensitivity_score": sensitivity_score,
        "acne_score": acne_score,
        "redness_score": redness_score,
        "pores_score": pores_score,
        "dark_circle_score": dark_circle_score,
        "advice": advice,
        "message": "ok",
    }
