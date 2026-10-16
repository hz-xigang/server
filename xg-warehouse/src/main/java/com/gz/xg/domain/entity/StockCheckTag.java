package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 扫描盘点条码明细表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("stockCheckTag")
public class StockCheckTag extends TagEntity {

    /**
     * 全局唯一主键ID
     */
    @TableId
    private String id;

    /**
     * 存货编码/料号(供U8核对)
     */
    private String inventoryCode;

    /**
     * 客户编码
     */
    private String customerCode;

    /**
     * 存货名称
     */
    private String inventoryName;

    /**
     * 规格型号
     */
    private String specs;

    /**
     * 该条码物料数量
     */
    private BigDecimal qty;

    /**
     * 主计量单位
     */
    private String unit;

    /**
     * U8批次号/批号(供U8核对)
     */
    private String u8Batch;

    /**
     * 关联生产工单号/单据号
     */
    private String prodOrderId;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 软删除逻辑标记(0:正常, 1:已删除)
     */
    private Integer deleted;

}
