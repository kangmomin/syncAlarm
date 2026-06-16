package com.syncalarm.core.missions

/**
 * 사진 미션용 지각적 해시(aHash, 8x8 평균 해시 64비트). 온디바이스 전용 — 사진은 서버로 전송하지 않는다(PRD F10).
 * 플랫폼(Android Bitmap) 의존을 분리하기 위해 8x8 그레이스케일 샘플 배열을 입력으로 받는다(JVM 테스트 가능).
 */
object PerceptualHash {

    /**
     * @param grayscale8x8 길이 64의 0..255 밝기 배열(행 우선)
     * @return 64비트 평균 해시
     */
    fun aHash(grayscale8x8: IntArray): Long {
        require(grayscale8x8.size == 64) { "expected 64 samples, got ${grayscale8x8.size}" }
        val avg = grayscale8x8.sum() / 64.0
        var hash = 0L
        for (i in 0 until 64) {
            if (grayscale8x8[i] >= avg) hash = hash or (1L shl i)
        }
        return hash
    }

    /** 두 해시의 유사도 0.0~1.0 (= 1 - 해밍거리/64). PhotoConfig.threshold 이상이면 통과. */
    fun similarity(a: Long, b: Long): Double {
        val diffBits = java.lang.Long.bitCount(a xor b)
        return 1.0 - diffBits / 64.0
    }
}
