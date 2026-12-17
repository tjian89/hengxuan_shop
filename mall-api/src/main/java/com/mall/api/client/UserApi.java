package com.mall.api.client;

import com.mall.api.dto.AddressDTO;
import com.mall.api.dto.LoginCredential;
import com.mall.api.dto.UserAuthDTO;
import com.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 用户域内部契约：登录校验、地址查询。都是只读或校验操作，便于重试。
 */
@FeignClient(name = "mall-user", path = "/internal/users", contextId = "userApi")
public interface UserApi {

    @PostMapping("/verify")
    Result<UserAuthDTO> verify(@RequestBody LoginCredential credential);

    @GetMapping("/{userId}/addresses/{addressId}")
    Result<AddressDTO> findAddress(@PathVariable("userId") Long userId,
                                   @PathVariable("addressId") Long addressId);
}
