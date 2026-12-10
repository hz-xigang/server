package com.gz.xg.domain.dto;

import cn.afterturn.easypoi.excel.annotation.Excel;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 用友旧库存 Excel 导入模型
 */
@Data
public class U8StockExcelDto {

    @Excel(name = "ERP单号")
    private String erpOrderNo;

    @Excel(name = "存货编码")
    private String inventoryCode;

    @Excel(name = "存货名称")
    private String inventoryName;

    @Excel(name = "库位编码")
    private String locCode;

    @Excel(name = "数量")
    private BigDecimal qty;
}
