package com.gz.xg.domain.req

import jakarta.validation.constraints.NotBlank

class AddStockCheck {

    /**
     * 扫描的数字化库位编码(如: A-01-02)
     */
    @NotBlank(message = "请扫描或输入库位")
    var locCode: String = ""

    /**
     * 库位ID(可选)
     */
    var locId: String? = null

    /**
     * 仓库编码(如: 01，可选，若不传则自动匹配库位所属仓库或默认01)
     */
    var warehouseCode: String? = null

    /**
     * 扫描到的条码号集合
     */
    var tagNos: List<String> = listOf()

    /**
     * 备注说明
     */
    var remark: String? = null

}
