/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.meshtastic.feature.messaging

import org.meshtastic.core.model.ImgbbExpiration
import org.meshtastic.core.model.LinkPreview
import org.meshtastic.core.network.service.ImgBBService
import org.meshtastic.core.network.service.JunkDataService
import org.meshtastic.core.network.service.LinkPreviewService
import org.meshtastic.core.network.service.MeshFilesService
import org.meshtastic.core.network.service.MeshPicService

internal object FakeMeshPicService : MeshPicService {
    override suspend fun uploadImage(imageBytes: ByteArray, filename: String, retentionHours: Int): Result<String> =
        Result.failure(UnsupportedOperationException("not used in this test"))
}

internal object FakeJunkDataService : JunkDataService {
    override suspend fun uploadImage(imageBytes: ByteArray, filename: String, retentionHours: Int): Result<String> =
        Result.failure(UnsupportedOperationException("not used in this test"))
}

internal object FakeMeshFilesService : MeshFilesService {
    override suspend fun uploadImage(imageBytes: ByteArray, filename: String): Result<String> =
        Result.failure(UnsupportedOperationException("not used in this test"))
}

internal object FakeImgBBService : ImgBBService {
    override suspend fun uploadImage(
        imageBytes: ByteArray,
        apiKey: String,
        expirationSeconds: Int?,
        filename: String,
    ): Result<String> = Result.failure(UnsupportedOperationException("not used in this test"))

    override suspend fun uploadImage(
        imageBytes: ByteArray,
        apiKey: String,
        expiration: ImgbbExpiration,
        filename: String,
    ): Result<String> = uploadImage(imageBytes, apiKey, expiration.seconds, filename)
}

internal object FakeLinkPreviewService : LinkPreviewService {
    override suspend fun getLinkPreview(url: String): LinkPreview? = null
}
