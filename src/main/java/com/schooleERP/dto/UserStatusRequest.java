package com.schooleERP.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import lombok.AllArgsConstructor;
import lombok.*;


@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor

public class UserStatusRequest {
    @NotNull(message = "Account Status is required")
    private Boolean enabled;


}
