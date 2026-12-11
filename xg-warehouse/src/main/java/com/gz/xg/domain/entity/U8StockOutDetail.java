package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * U8 旧库存出库明细表
 */
@Data
@TableName("U8StockOutDetail")
public class U8StockOutDetail {

    /**
     * 主键 ID
     */
    @TableId
    private String id;

    /**
     * 父级 U8 出库主表 ID
     */
    private String outId;

    /**
     * 关联 U8StockTag 主键 ID
     */
    private String tagId;

    /**
     * U8 打标流水号
     */
    private String tagNo;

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
     * 库位编码
     */
    private String locCode;

    /**
     * 库位 ID
     */
    private String locId;

    /**
     * 本次出库数量
     */
    private BigDecimal qty;

    /**
     * 逻辑删除标记(0:正常, 1:已删除)
     */
    private Boolean deleted;
}
