package com.schooleERP.dto;
import com.schooleERP.enums.RoleName;
import jakarta.validation.constraints.*;
import jakarta.validation.constraints.Size;
import lombok.*;


@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor

public class UserUpdateRequest {
    @NotBlank(message = "Username is required")
    @Size(min = 2, max = 50)
    private String UserName;

    @NotBlank(message = "Email is required")
    @Email(message = "Email is not valid")
    @Size(max=100)
    private String Email;

    @NotNull(message = "Role is  required")
    private RoleName role;
}
