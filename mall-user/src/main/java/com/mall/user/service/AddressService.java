package com.mall.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mall.api.dto.AddressDTO;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.user.dto.AddressRequest;
import com.mall.user.dto.AddressVO;
import com.mall.user.entity.UserAddress;
import com.mall.user.mapper.UserAddressMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AddressService {

    private final UserAddressMapper addressMapper;

    public AddressService(UserAddressMapper addressMapper) {
        this.addressMapper = addressMapper;
    }

    public List<AddressVO> list(Long userId) {
        return addressMapper.selectList(Wrappers.<UserAddress>lambdaQuery()
                        .eq(UserAddress::getUserId, userId)
                        .orderByDesc(UserAddress::getIsDefault)
                        .orderByDesc(UserAddress::getUpdatedAt))
                .stream().map(this::toVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long add(Long userId, AddressRequest request) {
        boolean first = addressMapper.selectCount(Wrappers.<UserAddress>lambdaQuery()
                .eq(UserAddress::getUserId, userId)) == 0;
        boolean makeDefault = first || Boolean.TRUE.equals(request.isDefault());
        if (makeDefault) {
            clearDefault(userId);
        }
        UserAddress address = new UserAddress();
        address.setUserId(userId);
        address.setReceiver(request.receiver());
        address.setPhone(request.phone());
        address.setProvince(request.province());
        address.setCity(request.city());
        address.setDistrict(request.district());
        address.setDetail(request.detail());
        address.setIsDefault(makeDefault ? 1 : 0);
        address.setCreatedAt(LocalDateTime.now());
        address.setUpdatedAt(LocalDateTime.now());
        addressMapper.insert(address);
        return address.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void setDefault(Long userId, Long addressId) {
        requireOwned(userId, addressId);
        clearDefault(userId);
        UserAddress address = new UserAddress();
        address.setId(addressId);
        address.setIsDefault(1);
        address.setUpdatedAt(LocalDateTime.now());
        addressMapper.updateById(address);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long addressId) {
        UserAddress address = requireOwned(userId, addressId);
        addressMapper.deleteById(addressId);
        if (address.getIsDefault() != null && address.getIsDefault() == 1) {
            UserAddress next = addressMapper.selectOne(Wrappers.<UserAddress>lambdaQuery()
                    .eq(UserAddress::getUserId, userId).orderByAsc(UserAddress::getId).last("limit 1"));
            if (next != null) {
                UserAddress patch = new UserAddress();
                patch.setId(next.getId());
                patch.setIsDefault(1);
                addressMapper.updateById(patch);
            }
        }
    }

    /** 下单校验：地址必须属于当前用户，且返回快照避免订单侧再查库。 */
    public AddressDTO findForCheckout(Long userId, Long addressId) {
        UserAddress address = requireOwned(userId, addressId);
        return new AddressDTO(address.getId(), address.getUserId(), address.getReceiver(), address.getPhone(),
                address.getProvince(), address.getCity(), address.getDistrict(), address.getDetail());
    }

    private UserAddress requireOwned(Long userId, Long addressId) {
        UserAddress address = addressMapper.selectById(addressId);
        if (address == null || !address.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.ADDRESS_NOT_FOUND);
        }
        return address;
    }

    private void clearDefault(Long userId) {
        UserAddress patch = new UserAddress();
        patch.setIsDefault(0);
        addressMapper.update(patch, Wrappers.<UserAddress>lambdaUpdate()
                .eq(UserAddress::getUserId, userId).eq(UserAddress::getIsDefault, 1));
    }

    private AddressVO toVO(UserAddress address) {
        return new AddressVO(address.getId(), address.getReceiver(), address.getPhone(),
                address.getProvince(), address.getCity(), address.getDistrict(), address.getDetail(),
                address.getIsDefault() != null && address.getIsDefault() == 1);
    }
}
