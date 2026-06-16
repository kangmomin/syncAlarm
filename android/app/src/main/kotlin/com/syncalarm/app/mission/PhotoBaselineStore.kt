package com.syncalarm.app.mission

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 사진 미션 기준 이미지 로컬 저장소(filesDir/baselines/<ref>). 사진은 기기 밖으로 나가지 않는다(PRD F10).
 * 저장(saveBaseline)은 알람 생성 UI(10단계)에서, 해시 조회(hashFor)는 미션 시점에 사용.
 */
@Singleton
class PhotoBaselineStore @Inject constructor(@ApplicationContext private val context: Context) {

    private fun dir(): File = File(context.filesDir, "baselines").apply { mkdirs() }
    private fun file(ref: String): File = File(dir(), ref)

    fun saveBaseline(ref: String, bitmap: Bitmap) {
        FileOutputStream(file(ref)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 기준 이미지의 지각적 해시. ref가 null이거나 파일이 없으면 null(→ 미션 폴백). */
    fun hashFor(ref: String?): Long? {
        if (ref.isNullOrEmpty()) return null
        val f = file(ref)
        if (!f.exists()) return null
        val bmp = BitmapFactory.decodeFile(f.path) ?: return null
        return try {
            ImageHashing.hash(bmp)
        } finally {
            bmp.recycle() // 미션마다 호출되므로 디코드한 Bitmap을 즉시 해제(누수 방지)
        }
    }
}
