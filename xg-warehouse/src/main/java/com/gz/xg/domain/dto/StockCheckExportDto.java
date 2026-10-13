package com.gz.xg.domain.dto;

import cn.afterturn.easypoi.excel.annotation.Excel;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 盘点明细 Excel 导出模型
 */
@Data
public class StockCheckExportDto {

    @Excel(name = "存货名称", width = 30)
    private String inventoryName;

    @Excel(name = "客户编码", width = 20)
    private String customerCode;

    @Excel(name = "规格型号", width = 25)
    private String specs;

    @Excel(name = "数量", width = 15)
    private BigDecimal qty;

    public StockCheckExportDto() {
    }

    public StockCheckExportDto(String inventoryName, String customerCode, String specs, BigDecimal qty) {
        this.inventoryName = inventoryName;
        this.customerCode = customerCode;
        this.specs = specs;
        this.qty = qty;
    }
}
