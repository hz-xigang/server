package com.gz.xg.u8.service

import com.gz.xg.exception.WebException
import com.gz.xg.u8.mapper.U8SqlMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * U8 链接服务器原生 SQL / 存储过程查询服务。
 */
@Service
class U8SqlService(
    private val u8SqlMapper: U8SqlMapper
) {

    /**
     * 通过 U8 存储过程 GetBatchProperty 查询原货位。
     * 使用 Propagation.NOT_SUPPORTED 挂起外层本地事务，避免 SQL Server 链接服务器触发 MSDTC 分布式事务（7391）。
     *
     * @param cinvcode 存货编码
     * @param cbatch   批次号
     * @return 原货位字符串；未查询到时返回 null
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun getBatchProperty(cinvcode: String, cbatch: String): String? {
        val cleanInvCode = cinvcode.trim()
        val cleanBatch = cbatch.trim()
        if (cleanInvCode.isBlank()) {
            throw WebException("存货编码不能为空")
        }
        if (cleanBatch.isBlank()) {
            throw WebException("批次号不能为空")
        }
        return u8SqlMapper.getBatchProperty(cleanInvCode, cleanBatch)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
    }
}
