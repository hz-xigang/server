package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 用友旧库存表（独立于实时动态库存 stockInventory）
 */
@Data
@TableName("U8Stock")
public class U8Stock {

    /**
     * 主键 ID
     */
    @TableId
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
     * 库位/货位唯一编码(如: A-02-05, Z01)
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

    /**
     * 逻辑删除标记
     */
    private Boolean deleted;
}
