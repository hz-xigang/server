package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * U8 旧库存打标主表
 */
@Data
@TableName("U8StockTag")
public class U8StockTag {

    /**
     * 主键 ID
     */
    @TableId
    private String id;

    /**
     * 打标流水号
     */
    private String tagNo;

    /**
     * 本次打标总数量
     */
    private BigDecimal qty;

    /**
     * 创建人 ID
     */
    private String userId;

    /**
     * 创建人真实姓名
     */
    private String realName;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 逻辑删除标记
     */
    private Boolean deleted;
}
