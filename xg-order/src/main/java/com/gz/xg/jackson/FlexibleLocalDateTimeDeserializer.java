package com.gz.xg.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 兼容多种常见日期/时间字符串的 LocalDateTime 反序列化器。
 * 支持 yyyy-MM-dd HH:mm:ss、yyyy-MM-dd 与 ISO-8601 格式。
 */
public class FlexibleLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String text = p.getValueAsString();
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        String clean = text.trim();
        if (clean.length() == 10 && clean.charAt(4) == '-' && clean.charAt(7) == '-') {
            return LocalDate.parse(clean, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay();
        }
        if (clean.length() == 19 && clean.charAt(10) == ' ') {
            return LocalDateTime.parse(clean, DATE_TIME_FORMATTER);
        }
        return LocalDateTime.parse(clean);
    }
}
