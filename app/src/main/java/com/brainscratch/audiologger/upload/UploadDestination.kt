package com.brainscratch.audiologger.upload

import java.io.File

enum class UploadDestination {
    NONE,         // ローカル保存のみ
    GOOGLE_DRIVE, // 将来の Google Drive API 用
    SMB_NAS       // 将来の自宅 NAS (SMB) 用
}

interface AudioUploader {
    suspend fun onSegmentCompleted(file: File): Result<Unit>
}

class NoOpUploader : AudioUploader {
    override suspend fun onSegmentCompleted(file: File): Result<Unit> = Result.success(Unit)
}

class DriveUploaderStub : AudioUploader {
    override suspend fun onSegmentCompleted(file: File): Result<Unit> {
        return Result.success(Unit)
    }
}

class SmbUploaderStub : AudioUploader {
    override suspend fun onSegmentCompleted(file: File): Result<Unit> {
        return Result.success(Unit)
    }
}

object UploaderFactory {
    fun create(destination: UploadDestination): AudioUploader = when (destination) {
        UploadDestination.NONE -> NoOpUploader()
        UploadDestination.GOOGLE_DRIVE -> DriveUploaderStub()
        UploadDestination.SMB_NAS -> SmbUploaderStub()
    }
}
