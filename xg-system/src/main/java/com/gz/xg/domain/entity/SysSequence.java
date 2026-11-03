package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Business sequence rule configuration.
 */
@Getter
@Setter
@TableName("sysSequence")
public class SysSequence {

    /**
     * Global unique primary key ID.
     */
    @TableId
    private String id;

    /**
     * Business type identifier.
     */
    private Integer bizType;

    /**
     * Prefix characters, for example SC in SC2026.
     */
    private String prefix;

    /**
     * Padding length of the sequence number part.
     */
    private Integer seqLength;

    /**
     * Current maximum used counter value.
     */
    private Integer currentValue;

    /**
     * Enabled status, true for enabled and false for disabled.
     */
    private Boolean status;

    /**
     * Configuration creation time.
     */
    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
