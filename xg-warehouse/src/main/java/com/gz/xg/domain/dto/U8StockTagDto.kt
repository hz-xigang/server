package com.gz.xg.domain.dto

import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * U8 旧库存打标单查询返回 DTO
 */
data class U8StockTagDto(
    val id: String? = null,
    val tagNo: String? = null,
    val qty: BigDecimal? = null,
    val userId: String? = null,
    val realName: String? = null,
    val createTime: LocalDateTime? = null,
    val details: List<U8StockTagDetailDto> = emptyList()
)

/**
 * U8 旧库存打标明细 DTO
 */
data class U8StockTagDetailDto(
    val id: String? = null,
    val tagId: String? = null,
    val u8StockId: String? = null,
    val erpOrderNo: String? = null,
    val inventoryCode: String? = null,
    val inventoryName: String? = null,
    val qty: BigDecimal? = null
)
