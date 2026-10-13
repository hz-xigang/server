package com.gz.xg.domain.search

data class StockCheckSearch(
    val no: String? = null,
    val locCode: String? = null,
    val warehouseCode: String? = null
) : BaseSearch()
