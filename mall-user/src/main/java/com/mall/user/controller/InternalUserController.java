package com.mall.user.controller;

import com.mall.api.dto.AddressDTO;
import com.mall.api.dto.LoginCredential;
import com.mall.api.dto.UserAuthDTO;
import com.mall.common.result.Result;
import com.mall.user.service.AddressService;
import com.mall.user.service.UserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内网接口。生产环境应由网关/安全组限制为集群内访问（不对外暴露 /internal/**）。
 */
@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    private final UserService userService;
    private final AddressService addressService;

    public InternalUserController(UserService userService, AddressService addressService) {
        this.userService = userService;
        this.addressService = addressService;
    }

    @PostMapping("/verify")
    public Result<UserAuthDTO> verify(@RequestBody LoginCredential credential) {
        return Result.ok(userService.verify(credential));
    }

    @GetMapping("/{userId}/addresses/{addressId}")
    public Result<AddressDTO> address(@PathVariable("userId") Long userId,
                                      @PathVariable("addressId") Long addressId) {
        return Result.ok(addressService.findForCheckout(userId, addressId));
    }
}
