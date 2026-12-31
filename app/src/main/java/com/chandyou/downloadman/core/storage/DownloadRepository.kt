package com.chandyou.downloadman.core.storage

import com.chandyou.downloadman.core.model.AdblockRule
import com.chandyou.downloadman.core.model.AdblockSource
import com.chandyou.downloadman.core.model.BrowserBookmark
import com.chandyou.downloadman.core.model.BrowserScript
import com.chandyou.downloadman.core.model.DownloadInfo
import com.chandyou.downloadman.core.model.DownloadPiece
import com.chandyou.downloadman.core.model.Header
import com.chandyou.downloadman.core.model.InfoAndPieces
import com.chandyou.downloadman.core.model.UserAgent
import com.chandyou.downloadman.core.system.DownloadFileStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.util.UUID

class DownloadRepository(
    private val dao: DownloadDao,
    private val storage: DownloadFileStorage,
    private val userAgentDao: UserAgentDao? = null,
    private val bookmarkDao: BrowserBookmarkDao? = null,
    private val adblockRuleDao: AdblockRuleDao? = null,
    private val adblockSourceDao: AdblockSourceDao? = null,
    private val browserScriptDao: BrowserScriptDao? = null
) {
    fun observeAllInfoAndPieces(): Flow<List<InfoAndPieces>> = dao.observeAllInfoAndPieces()

    fun observeInfoAndPiecesById(id: UUID): Flow<InfoAndPieces?> = dao.observeInfoAndPiecesById(id)

    fun observeBookmarks(): Flow<List<BrowserBookmark>> = bookmarkDao?.observeAll() ?: emptyFlow()

    suspend fun getBookmarkByUrl(url: String): BrowserBookmark? = bookmarkDao?.getByUrl(url)

    suspend fun upsertBookmark(bookmark: BrowserBookmark) {
        bookmarkDao?.upsert(bookmark)
    }

    suspend fun updateBookmark(oldBookmark: BrowserBookmark, newName: String, newUrl: String) {
        val dao = bookmarkDao ?: return
        if (oldBookmark.url != newUrl) {
            dao.delete(listOf(oldBookmark))
        }
        dao.upsert(oldBookmark.copy(name = newName, url = newUrl))
    }

    suspend fun deleteBookmarks(bookmarks: List<BrowserBookmark>) {
        bookmarkDao?.delete(bookmarks)
    }

    fun observeAdblockRules(): Flow<List<AdblockRule>> = adblockRuleDao?.observeAll() ?: emptyFlow()

    fun observeAdblockRuleCount(): Flow<Int> = adblockRuleDao?.observeCount() ?: emptyFlow()

    suspend fun addAdblockRule(rule: AdblockRule) {
        adblockRuleDao?.insert(rule)
    }

    suspend fun addAdblockRules(rules: List<AdblockRule>) {
        if (rules.isNotEmpty()) adblockRuleDao?.insertAll(rules)
    }

    suspend fun updateAdblockRule(rule: AdblockRule) {
        adblockRuleDao?.update(rule)
    }

    suspend fun deleteAdblockRule(rule: AdblockRule) {
        adblockRuleDao?.delete(rule)
    }

    suspend fun clearAdblockRules() {
        adblockRuleDao?.clearAll()
    }

    suspend fun clearHostCssRules(host: String) {
        val clean = host.trim().lowercase().removePrefix("www.")
        if (clean.isNotEmpty()) {
            adblockRuleDao?.deleteCustomCssForHost(clean)
        }
    }

    fun observeAdblockSources(): Flow<List<AdblockSource>> = adblockSourceDao?.observeAll() ?: emptyFlow()

    suspend fun getEnabledAdblockSources(): List<AdblockSource> = adblockSourceDao?.getEnabled() ?: emptyList()

    suspend fun addAdblockSource(source: AdblockSource): Long = adblockSourceDao?.insert(source) ?: -1L

    suspend fun updateAdblockSource(source: AdblockSource) {
        adblockSourceDao?.update(source)
    }

    suspend fun deleteAdblockSource(source: AdblockSource) {
        adblockRuleDao?.deleteBySourceId(source.id)
        adblockSourceDao?.delete(source)
    }

    suspend fun replaceRulesForSource(source: AdblockSource, parsedRules: List<AdblockRule>) {
        adblockRuleDao?.replaceForSource(source.id, parsedRules)
        adblockSourceDao?.update(
            source.copy(
                ruleCount = parsedRules.size,
                lastUpdatedMs = System.currentTimeMillis()
            )
        )
    }

    fun observeBrowserScripts(): Flow<List<BrowserScript>> = browserScriptDao?.observeAll() ?: emptyFlow()

    suspend fun saveBrowserScript(script: BrowserScript): Long = browserScriptDao?.insert(script) ?: -1L

    suspend fun deleteBrowserScript(script: BrowserScript) {
        browserScriptDao?.delete(script)
    }

    fun observeUserAgents(): Flow<List<UserAgent>> = userAgentDao?.observeAll() ?: emptyFlow()

    suspend fun addUserAgent(userAgent: String) {
        userAgentDao?.insert(UserAgent(userAgent = userAgent))
    }

    suspend fun deleteUserAgent(agent: UserAgent) {
        if (!agent.readOnly) {
            userAgentDao?.delete(agent)
        }
    }

    suspend fun addInfo(info: DownloadInfo, headers: List<Header> = emptyList()) {
        dao.addInfo(info, headers)
    }

    suspend fun replaceInfoByUrl(info: DownloadInfo, headers: List<Header> = emptyList()) {
        dao.replaceInfoByUrl(info, headers)
    }

    suspend fun updateInfo(info: DownloadInfo, rebuildPieces: Boolean = false) {
        if (rebuildPieces) {
            dao.updateInfoWithPieces(info)
        } else {
            dao.updateInfo(info)
        }
    }

    suspend fun deleteInfo(info: DownloadInfo, withFile: Boolean) {
        dao.deleteInfo(info)
        if (withFile) {
            storage.getFileUri(info.dirPath, info.fileName)?.let { fileUri ->
                runCatching { storage.deleteFile(fileUri) }
            }
        }
    }

    suspend fun getInfoById(id: UUID): DownloadInfo? = dao.getInfoById(id)

    suspend fun updatePiece(piece: DownloadPiece): Int = dao.updatePiece(piece)

    suspend fun getPiecesById(infoId: UUID): List<DownloadPiece> = dao.getPiecesById(infoId)

    suspend fun getHeadersById(infoId: UUID): List<Header> = dao.getHeadersById(infoId)

    suspend fun upsertHeader(infoId: UUID, name: String, value: String?) {
        dao.deleteHeaderByName(infoId, name)
        dao.insertHeader(Header(infoId = infoId, name = name, value = value))
    }
}
