package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * U8 旧库存打标明细表
 */
@Data
@TableName("U8StockTagDetail")
public class U8StockTagDetail {

    /**
     * 主键 ID
     */
    @TableId
    private String id;

    /**
     * 父级打标主表 ID
     */
    private String tagId;

    /**
     * 关联 U8Stock 主键 ID
     */
    private String u8StockId;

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
     * 本次打标数量
     */
    private BigDecimal qty;

    /**
     * 逻辑删除标记
     */
    private Boolean deleted;
}
