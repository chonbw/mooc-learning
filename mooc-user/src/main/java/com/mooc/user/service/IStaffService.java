package com.mooc.user.service;

import com.mooc.common.domain.dto.PageDTO;
import com.mooc.user.domain.query.UserPageQuery;
import com.mooc.user.domain.vo.StaffVO;

/**
 * <p>
 * 员工详情表 服务类
 * </p>
 *
 * @author 虎哥
 * @since 2022-07-12
 */
public interface IStaffService {
    PageDTO<StaffVO> queryStaffPage(UserPageQuery pageQuery);
}
