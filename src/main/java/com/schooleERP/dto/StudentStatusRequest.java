package com.schooleERP.dto;

import com.schooleERP.enums.StudentStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor

public class StudentStatusRequest {

    @NotNull(message = "Students status is required")
    private StudentStatus status;

    @NotBlank(message =  "Reason for status chanege is required")
    @Size(max =  500, message = "Reason for status change must not exceed 500 characters")
    private String reason;

}
