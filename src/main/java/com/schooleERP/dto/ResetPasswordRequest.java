package com.schooleERP.dto;


import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ResetPasswordRequest {
    @NotBlank(message = "New password is required")
    @Size(min = 8,max = 72)
    private String newPassword;


    @NotBlank(message = "Confirm password is required")
    private String confirmPassword;

}
