package com.giftledger.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;

@Data
public class RecordQuery {

    private long pageNum = 1;
    private long pageSize = 20;

    private Long contactId;
    private String direction;
    private String reason;
    private String keyword;

    /** 是否连已作废的一起查，默认不查 */
    private Boolean includeVoided = false;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
}
