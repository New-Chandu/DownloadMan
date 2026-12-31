package com.chandyou.downloadman.core.storage

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.DownloadPiece
import com.chandyou.downloadman.core.model.Header
import com.chandyou.downloadman.core.model.InfoAndPieces
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Dao
interface DownloadDao {
    @Insert
    suspend fun insertInfo(info: DownloadInfo)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPieces(pieces: List<DownloadPiece>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHeaders(headers: List<Header>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHeader(header: Header)

    @Transaction
    suspend fun addInfo(info: DownloadInfo, headers: List<Header> = emptyList()) {
        insertInfo(info)
        insertPieces(info.makePieces())
        if (headers.isNotEmpty()) {
            insertHeaders(headers)
        }
    }

    @Query("DELETE FROM DownloadInfo WHERE url = :url")
    suspend fun deleteInfoByUrl(url: String)

    @Transaction
    suspend fun replaceInfoByUrl(info: DownloadInfo, headers: List<Header> = emptyList()) {
        deleteInfoByUrl(info.url)
        addInfo(info, headers)
    }

    @Delete
    suspend fun deleteInfo(info: DownloadInfo)

    @Update
    suspend fun updateInfo(info: DownloadInfo)

    @Query("DELETE FROM DownloadPiece WHERE infoId = :infoId")
    suspend fun deletePieces(infoId: UUID)

    @Transaction
    suspend fun updateInfoWithPieces(info: DownloadInfo) {
        updateInfo(info)
        deletePieces(info.id)
        insertPieces(info.makePieces())
    }

    @Transaction
    @Query("SELECT * FROM DownloadInfo")
    fun observeAllInfoAndPieces(): Flow<List<InfoAndPieces>>

    @Transaction
    @Query("SELECT * FROM DownloadInfo WHERE id = :id")
    fun observeInfoAndPiecesById(id: UUID): Flow<InfoAndPieces?>

    @Query("SELECT * FROM DownloadInfo WHERE id = :id")
    suspend fun getInfoById(id: UUID): DownloadInfo?

    @Update
    suspend fun updatePiece(piece: DownloadPiece): Int

    @Query("SELECT * FROM DownloadPiece WHERE infoId = :infoId ORDER BY pieceIndex ASC")
    suspend fun getPiecesById(infoId: UUID): List<DownloadPiece>

    @Query("SELECT * FROM download_info_headers WHERE infoId = :infoId")
    suspend fun getHeadersById(infoId: UUID): List<Header>

    @Query("DELETE FROM download_info_headers WHERE infoId = :infoId AND name = :name")
    suspend fun deleteHeaderByName(infoId: UUID, name: String)
}
