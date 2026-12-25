package com.gz.xg.domain.req

import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import java.math.BigDecimal

/**
 * 新增 U8 打标单请求
 */
data class AddU8StockTagReq(
    val tempId: String? = null,

    @field:NotEmpty(message = "打标明细不能为空")
    @field:Valid
    val items: List<U8StockTagItemReq> = emptyList()
)

data class U8StockTagItemReq(
    @field:NotBlank(message = "u8StockId不能为空")
    val u8StockId: String = "",

    @field:NotNull(message = "qty不能为空")
    @field:DecimalMin(value = "0.01", message = "qty必须大于0")
    val qty: BigDecimal = BigDecimal.ZERO
)
