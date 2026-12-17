package com.mall.user.controller;

import com.mall.common.result.Result;
import com.mall.common.security.UserContext;
import com.mall.user.dto.AddressRequest;
import com.mall.user.dto.AddressVO;
import com.mall.user.dto.RegisterRequest;
import com.mall.user.dto.UserProfileVO;
import com.mall.user.service.AddressService;
import com.mall.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final AddressService addressService;

    public UserController(UserService userService, AddressService addressService) {
        this.userService = userService;
        this.addressService = addressService;
    }

    /** 注册是白名单接口，网关放行。 */
    @PostMapping("/register")
    public Result<Long> register(@Valid @RequestBody RegisterRequest request) {
        return Result.ok(userService.register(request));
    }

    @GetMapping("/me")
    public Result<UserProfileVO> me() {
        return Result.ok(userService.profile(currentUserId()));
    }

    @GetMapping("/me/addresses")
    public Result<List<AddressVO>> addresses() {
        return Result.ok(addressService.list(currentUserId()));
    }

    @PostMapping("/me/addresses")
    public Result<Long> addAddress(@Valid @RequestBody AddressRequest request) {
        return Result.ok(addressService.add(currentUserId(), request));
    }

    @PostMapping("/me/addresses/{id}/default")
    public Result<Void> setDefault(@PathVariable("id") Long id) {
        addressService.setDefault(currentUserId(), id);
        return Result.ok();
    }

    @DeleteMapping("/me/addresses/{id}")
    public Result<Void> deleteAddress(@PathVariable("id") Long id) {
        addressService.delete(currentUserId(), id);
        return Result.ok();
    }

    private Long currentUserId() {
        return UserContext.requireUserId();
    }
}
