package com.mall.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mall.api.dto.LoginCredential;
import com.mall.api.dto.UserAuthDTO;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.user.dto.RegisterRequest;
import com.mall.user.dto.UserProfileVO;
import com.mall.user.entity.User;
import com.mall.user.mapper.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long register(RegisterRequest request) {
        if (userMapper.exists(Wrappers.<User>lambdaQuery().eq(User::getUsername, request.username()))) {
            throw new BizException(ErrorCode.USER_EXISTS, "用户名已被注册");
        }
        if (request.phone() != null && !request.phone().isBlank()
                && userMapper.exists(Wrappers.<User>lambdaQuery().eq(User::getPhone, request.phone()))) {
            throw new BizException(ErrorCode.USER_EXISTS, "手机号已被注册");
        }
        User user = new User();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setPhone(request.phone());
        user.setNickname(request.nickname() == null || request.nickname().isBlank()
                ? request.username() : request.nickname());
        user.setStatus(1);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(user);
        return user.getId();
    }

    public UserProfileVO profile(Long userId) {
        User user = requireUser(userId);
        return new UserProfileVO(user.getId(), user.getUsername(), user.getPhone(),
                user.getNickname(), user.getAvatar(), user.getStatus());
    }

    /** 供认证服务内网调用：只做凭证校验，不签发令牌。 */
    public UserAuthDTO verify(LoginCredential credential) {
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getUsername, credential.username()).last("limit 1"));
        if (user == null || !passwordEncoder.matches(credential.password(), user.getPassword())) {
            throw new BizException(ErrorCode.USER_PASSWORD_ERROR);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.USER_DISABLED);
        }
        return new UserAuthDTO(user.getId(), user.getUsername(), user.getPassword(), user.getStatus());
    }

    public User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.USER_NOT_FOUND);
        }
        return user;
    }
}
