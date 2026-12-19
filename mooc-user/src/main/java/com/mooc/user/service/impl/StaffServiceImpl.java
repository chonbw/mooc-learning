package com.mooc.user.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mooc.api.cache.RoleCache;
import com.mooc.common.domain.dto.PageDTO;
import com.mooc.common.enums.UserType;
import com.mooc.common.utils.BeanUtils;
import com.mooc.user.domain.po.UserDetail;
import com.mooc.user.domain.query.UserPageQuery;
import com.mooc.user.domain.vo.StaffVO;
import com.mooc.user.service.IStaffService;
import com.mooc.user.service.IUserDetailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 员工详情表 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2022-07-12
 */
@Service
@RequiredArgsConstructor
public class StaffServiceImpl implements IStaffService {

    private final IUserDetailService detailService;
    private final RoleCache roleCache;
    @Override
    public PageDTO<StaffVO> queryStaffPage(UserPageQuery query) {
        // 1.搜索
        Page<UserDetail> p = detailService.queryUserDetailByPage(query, UserType.STAFF);
        // 2.处理vo
        return PageDTO.of(p, u -> {
            StaffVO v = BeanUtils.toBean(u, StaffVO.class);
            v.setRoleName(roleCache.getRoleName(u.getRoleId()));
            return v;
        });
    }
}
