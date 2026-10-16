package com.gz.xg.domain.dto;

import cn.afterturn.easypoi.excel.annotation.Excel;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 盘点明细 Excel 导出模型
 */
@Data
public class StockCheckExportDto {

    @Excel(name = "存货编码", width = 20, orderNum = "1")
    private String inventoryCode;

    @Excel(name = "存货名称", width = 30, orderNum = "2")
    private String inventoryName;

    @Excel(name = "客户编码", width = 20, orderNum = "3")
    private String customerCode;

    @Excel(name = "规格型号", width = 25, orderNum = "4")
    private String specs;

    @Excel(name = "数量", width = 15, orderNum = "5")
    private BigDecimal qty;

    @Excel(name = "库位", width = 20, orderNum = "6")
    private String locCode;

    public StockCheckExportDto() {
    }

    public StockCheckExportDto(String inventoryCode, String inventoryName, String customerCode, String specs, BigDecimal qty, String locCode) {
        this.inventoryCode = inventoryCode;
        this.inventoryName = inventoryName;
        this.customerCode = customerCode;
        this.specs = specs;
        this.qty = qty;
        this.locCode = locCode;
    }

    public StockCheckExportDto(String inventoryName, String customerCode, String specs, BigDecimal qty, String locCode) {
        this(null, inventoryName, customerCode, specs, qty, locCode);
    }
}
