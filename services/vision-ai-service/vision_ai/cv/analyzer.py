import cv2
import numpy as np

from locator_common import LocatorError
from vision_ai.models import OpenCvFeatures, VisualComparisonBreakdown


def decode_image_in_memory(image_bytes: bytes) -> np.ndarray:
    """Decodes raw image bytes strictly in memory without writing to disk."""
    if not image_bytes:
        raise LocatorError.bad_request("VISION_EMPTY_IMAGE", "Image byte stream is empty")
    array = np.frombuffer(image_bytes, dtype=np.uint8)
    decoded = cv2.imdecode(array, cv2.IMREAD_COLOR)
    if decoded is None or decoded.size == 0:
        raise LocatorError.bad_request("VISION_INVALID_IMAGE", "Unable to decode image bytes with OpenCV")
    return decoded


def detect_signboard_regions(gray: np.ndarray) -> list[tuple[int, int, int, int]]:
    """Detects high-contrast rectangular text/signboard regions for downstream OCR."""
    height, width = gray.shape[:2]
    image_area = float(max(1, height * width))
    blurred = cv2.GaussianBlur(gray, (5, 5), 0)
    edges = cv2.Canny(blurred, 50, 150)
    kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (11, 3))
    dilated = cv2.dilate(edges, kernel, iterations=1)
    contours, _ = cv2.findContours(dilated, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)

    candidates: list[tuple[int, int, int, int]] = []
    for contour in contours:
        x, y, w, h = cv2.boundingRect(contour)
        box_area = float(w * h)
        aspect = w / float(max(1, h))
        if (
            box_area >= image_area * 0.008
            and box_area <= image_area * 0.65
            and 1.2 <= aspect <= 12.0
            and w >= 28
            and h >= 12
        ):
            candidates.append((x, y, w, h))
    candidates.sort(key=lambda rect: rect[2] * rect[3], reverse=True)
    return candidates[:8]


def _classify_dominant_color(image_bgr: np.ndarray) -> str:
    hsv = cv2.cvtColor(image_bgr, cv2.COLOR_BGR2HSV)
    mean_v = float(np.mean(hsv[:, :, 2]))
    mean_s = float(np.mean(hsv[:, :, 1]))
    if mean_v < 55:
        return "dark"
    if mean_s < 35:
        return "bright" if mean_v > 180 else "neutral"

    saturated_hues = hsv[:, :, 0][hsv[:, :, 1] >= 45]
    if saturated_hues.size == 0:
        return "neutral"
    median_hue = float(np.median(saturated_hues))
    if median_hue < 12 or median_hue >= 165:
        return "red"
    if median_hue < 34:
        return "yellow"
    if median_hue < 85:
        return "green"
    if median_hue < 130:
        return "blue"
    return "neutral"


def extract_cv_features(image_bgr: np.ndarray) -> OpenCvFeatures:
    height, width = image_bgr.shape[:2]
    gray = cv2.cvtColor(image_bgr, cv2.COLOR_BGR2GRAY)

    brightness_mean = float(np.mean(gray))
    contrast_std = float(np.std(gray))
    sharpness = float(cv2.Laplacian(gray, cv2.CV_64F).var())
    edges = cv2.Canny(gray, 80, 180)
    edge_density = float(np.count_nonzero(edges)) / float(max(1, width * height))
    signboards = detect_signboard_regions(gray)
    dominant_color = _classify_dominant_color(image_bgr)

    warning: str | None = None
    if brightness_mean < 45.0:
        warning = "Low-light image detected; signboard visibility may be reduced."
    elif sharpness < 25.0 and contrast_std > 5.0:
        warning = "Motion blur or soft focus detected; text cues may have lower confidence."

    return OpenCvFeatures(
        widthPx=int(width),
        heightPx=int(height),
        brightnessMean=round(brightness_mean, 2),
        contrastStd=round(contrast_std, 2),
        sharpnessLaplacian=round(sharpness, 2),
        edgeDensity=round(edge_density, 4),
        dominantColorName=dominant_color,
        hasSignboardRegion=len(signboards) > 0,
        signboardCandidateCount=len(signboards),
        qualityWarning=warning,
    )


def _compute_dhash_bits(gray: np.ndarray) -> np.ndarray:
    resized = cv2.resize(gray, (9, 8), interpolation=cv2.INTER_AREA)
    return (resized[:, 1:] > resized[:, :-1]).flatten()


def _compare_orb_features(gray_a: np.ndarray, gray_b: np.ndarray) -> tuple[float, bool]:
    orb = cv2.ORB_create(nfeatures=256)
    kp_a, desc_a = orb.detectAndCompute(gray_a, None)
    kp_b, desc_b = orb.detectAndCompute(gray_b, None)
    if desc_a is None or desc_b is None or len(kp_a) == 0 or len(kp_b) == 0:
        return 0.0, False
    matcher = cv2.BFMatcher(cv2.NORM_HAMMING, crossCheck=True)
    matches = matcher.match(desc_a, desc_b)
    if not matches:
        return 0.0, True
    good = [m for m in matches if m.distance <= 52.0]
    denom = float(min(len(kp_a), len(kp_b)))
    return min(1.0, len(good) / max(1.0, denom)), True


def compare_image_bytes(bytes_a: bytes, bytes_b: bytes) -> tuple[float, bool, VisualComparisonBreakdown, str]:
    img_a = decode_image_in_memory(bytes_a)
    img_b = decode_image_in_memory(bytes_b)
    try:
        gray_a = cv2.cvtColor(img_a, cv2.COLOR_BGR2GRAY)
        gray_b = cv2.cvtColor(img_b, cv2.COLOR_BGR2GRAY)

        dhash_a = _compute_dhash_bits(gray_a)
        dhash_b = _compute_dhash_bits(gray_b)
        dhash_sim = float(np.mean(dhash_a == dhash_b))

        hsv_a = cv2.cvtColor(img_a, cv2.COLOR_BGR2HSV)
        hsv_b = cv2.cvtColor(img_b, cv2.COLOR_BGR2HSV)
        hist_a = cv2.calcHist([hsv_a], [0, 1], None, [18, 16], [0, 180, 0, 256])
        hist_b = cv2.calcHist([hsv_b], [0, 1], None, [18, 16], [0, 180, 0, 256])
        cv2.normalize(hist_a, hist_a, 0, 1, cv2.NORM_MINMAX)
        cv2.normalize(hist_b, hist_b, 0, 1, cv2.NORM_MINMAX)
        hist_corr = max(0.0, min(1.0, float(cv2.compareHist(hist_a, hist_b, cv2.HISTCMP_CORREL))))

        small_a = cv2.resize(gray_a, (64, 64), interpolation=cv2.INTER_AREA).astype(np.float32)
        small_b = cv2.resize(gray_b, (64, 64), interpolation=cv2.INTER_AREA).astype(np.float32)
        structural_sim = max(0.0, min(1.0, 1.0 - float(np.mean(np.abs(small_a - small_b))) / 255.0))

        orb_score, has_orb = _compare_orb_features(gray_a, gray_b)

        if has_orb:
            score = 0.25 * dhash_sim + 0.25 * hist_corr + 0.25 * orb_score + 0.25 * structural_sim
        else:
            score = 0.34 * dhash_sim + 0.33 * hist_corr + 0.33 * structural_sim

        score = round(max(0.0, min(1.0, score)), 4)
        same_location = score >= 0.72
        breakdown = VisualComparisonBreakdown(
            dhashSimilarity=round(dhash_sim, 4),
            histogramCorrelation=round(hist_corr, 4),
            featureMatchScore=round(orb_score, 4),
            structuralSimilarity=round(structural_sim, 4),
        )
        summary = (
            "Strong visual match consistent with the same entrance or handover spot."
            if same_location
            else "Distinct visual characteristics suggest different locations or angles."
        )
        return score, same_location, breakdown, summary
    finally:
        del img_a, img_b
