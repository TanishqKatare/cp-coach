package com.cpcoach.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class ErrorDto {

    private int status;
    private String error;
    private String message;
    private LocalDateTime timestamp;
}
