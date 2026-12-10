package com.gz.xg.domain.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 用友旧库存 DTO
 */
@Data
public class U8StockDto {

    /**
     * 主键 ID
     */
    private String id;

    /**
     * 对应对接用友的销售单号/采购单号
     */
    private String erpOrderNo;

    /**
     * 用友系统的存货编码
     */
    private String inventoryCode;

    /**
     * 用友系统的存货名称
     */
    private String inventoryName;

    /**
     * 库位/货位唯一编码
     */
    private String locCode;

    /**
     * 库位id
     */
    private String locId;

    /**
     * 数量
     */
    private BigDecimal qty;
}
