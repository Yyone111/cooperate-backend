package com.ityy.cooperate.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ityy.cooperate.common.ErrorCode;
import com.ityy.cooperate.exception.BusinessException;
import com.ityy.cooperate.model.domain.User;
import com.ityy.cooperate.model.domain.UserTeam;
import com.ityy.cooperate.model.dto.TeamQuery;
import com.ityy.cooperate.model.enums.TeamStatusEnum;
import com.ityy.cooperate.model.request.TeamJoinRequest;
import com.ityy.cooperate.model.request.TeamQuitRequest;
import com.ityy.cooperate.model.request.TeamUpdateRequest;
import com.ityy.cooperate.model.vo.TeamUserVO;
import com.ityy.cooperate.model.vo.UserVO;
import com.ityy.cooperate.service.TeamService;
import com.ityy.cooperate.model.domain.Team;
import com.ityy.cooperate.mapper.TeamMapper;
import com.ityy.cooperate.service.UserService;
import com.ityy.cooperate.service.UserTeamService;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 队伍服务实现类
 *
 */
@Service
public class TeamServiceImpl extends ServiceImpl<TeamMapper, Team>
        implements TeamService {

    @Resource
    private UserTeamService userTeamService;

    @Resource
    private UserService userService;

    @Resource
    private RedissonClient redissonClient;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public long addTeam(Team team, User loginUser) {
        if (team == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        if (loginUser == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN);
        }

        final long userId = loginUser.getId();
        RLock lock = redissonClient.getLock("cooperate:add_team:" + userId);

        try {
            // tryLock：等待3秒，持有10秒自动释放
            if (!lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "系统繁忙，请稍后重试");
            }

            try {
                // ===== 业务校验（和原来一样，只改 expireTime 判空）=====
                int maxNum = Optional.ofNullable(team.getMaxNum()).orElse(0);
                if (maxNum < 1 || maxNum > 20) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "队伍人数不满足要求");
                }

                String name = team.getName();
                if (StringUtils.isBlank(name) || name.length() > 20) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "队伍标题不满足要求");
                }

                String description = team.getDescription();
                if (StringUtils.isNotBlank(description) && description.length() > 512) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "队伍描述过长");
                }

                int status = Optional.ofNullable(team.getStatus()).orElse(0);
                TeamStatusEnum statusEnum = TeamStatusEnum.getEnumByValue(status);
                if (statusEnum == null) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "队伍状态不满足要求");
                }

                String password = team.getPassword();
                if (TeamStatusEnum.SECRET.equals(statusEnum)) {
                    if (StringUtils.isBlank(password) || password.length() > 32) {
                        throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码设置不正确");
                    }
                }

                // expireTime 判空
                Date expireTime = team.getExpireTime();
                if (expireTime != null && new Date().after(expireTime)) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "超时时间不能早于当前时间");
                }

                QueryWrapper<Team> queryWrapper = new QueryWrapper<>();
                queryWrapper.eq("userId", userId);
                long hasTeamNum = this.count(queryWrapper);
                if (hasTeamNum >= 5) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户最多创建 5 个队伍");
                }

                team.setId(null);
                team.setUserId(userId);
                boolean result = this.save(team);
                Long teamId = team.getId();
                if (!result || teamId == null) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "创建队伍失败");
                }


                UserTeam userTeam = new UserTeam();
                userTeam.setUserId(userId);
                userTeam.setTeamId(teamId);
                userTeam.setJoinTime(new Date());
                result = userTeamService.save(userTeam);
                if (!result) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "创建队伍失败");
                }

                return teamId;

            } finally {
                // 释放锁
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "获取锁被中断");
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("addTeam error: {}", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR);
        }
    }

    @Override
    public Page<TeamUserVO> listTeams(TeamQuery teamQuery, boolean isAdmin) {
        QueryWrapper<Team> queryWrapper = buildQueryWrapper(teamQuery, isAdmin);

        // 分页查询
        Page<Team> page = new Page<>(teamQuery.getPageNum(), teamQuery.getPageSize());
        Page<Team> teamPage = this.page(page, queryWrapper);

        // 组装返回数据（关联用户信息）
        List<TeamUserVO> teamUserVOList = teamListToTeamUserVOList(teamPage.getRecords());

        // 构造分页返回对象
        Page<TeamUserVO> resultPage = new Page<>(teamPage.getCurrent(), teamPage.getSize(), teamPage.getTotal());
        resultPage.setRecords(teamUserVOList);
        return resultPage;
    }

    /**
     * 构建队伍查询条件
     */
    private QueryWrapper<Team> buildQueryWrapper(TeamQuery teamQuery, boolean isAdmin) {
        if (teamQuery == null) {
            teamQuery = new TeamQuery();
        }

        QueryWrapper<Team> queryWrapper = new QueryWrapper<>();

        // 1. 状态处理
        Integer status = teamQuery.getStatus();
        TeamStatusEnum statusEnum = TeamStatusEnum.getEnumByValue(status);

        if (statusEnum != null) {
            // 用户指定了状态：按指定状态精确查询
            // 权限校验：非管理员不能查询私有队伍
            if (!isAdmin && TeamStatusEnum.PRIVATE.equals(statusEnum)) {
                throw new BusinessException(ErrorCode.NO_AUTH, "普通用户不能查看私有队伍");
            }
            queryWrapper.eq("status", statusEnum.getValue());
        } else {
            // 用户未指定状态
            if (!isAdmin) {
                // 普通用户：查看公开和加密队伍（排除私有）
                queryWrapper.in("status",
                        TeamStatusEnum.PUBLIC.getValue(),
                        TeamStatusEnum.SECRET.getValue());
            }
            // 管理员：不添加状态过滤，查看所有队伍
        }

        // 2. 构建查询条件
        Long id = teamQuery.getId();
        if (id != null && id > 0) {
            queryWrapper.eq("id", id);
        }

        List<Long> idList = teamQuery.getIdList();
        if (CollectionUtils.isNotEmpty(idList)) {
            queryWrapper.in("id", idList);
        }

        String searchText = teamQuery.getSearchText();
        if (StringUtils.isNotBlank(searchText)) {
            queryWrapper.and(qw -> qw.like("name", searchText).or().like("description", searchText));
        }

        String name = teamQuery.getName();
        if (StringUtils.isNotBlank(name)) {
            queryWrapper.like("name", name);
        }

        String description = teamQuery.getDescription();
        if (StringUtils.isNotBlank(description)) {
            queryWrapper.like("description", description);
        }

        Integer maxNum = teamQuery.getMaxNum();
        if (maxNum != null && maxNum > 0) {
            queryWrapper.eq("maxNum", maxNum);
        }

        Long userId = teamQuery.getUserId();
        if (userId != null && userId > 0) {
            queryWrapper.eq("userId", userId);
        }

        // 3. 过期时间过滤：只展示未过期或永不过期的队伍
        queryWrapper.and(qw -> qw.gt("expireTime", new Date()).or().isNull("expireTime"));

        return queryWrapper;
    }

    /**
     * 将 Team 列表转换为 TeamUserVO 列表（含创建人信息）
     */
    private List<TeamUserVO> teamListToTeamUserVOList(List<Team> teamList) {
        List<TeamUserVO> teamUserVOList = new ArrayList<>();
        for (Team team : teamList) {
            Long creatorId = team.getUserId();
            if (creatorId == null) {
                continue;
            }

            User user = userService.getById(creatorId);

            TeamUserVO teamUserVO = new TeamUserVO();
            BeanUtils.copyProperties(team, teamUserVO);

            if (user != null) {
                UserVO userVO = new UserVO();
                BeanUtils.copyProperties(user, userVO);
                teamUserVO.setCreateUser(userVO);
            }

            teamUserVOList.add(teamUserVO);
        }
        return teamUserVOList;
    }

    @Override
    public boolean updateTeam(TeamUpdateRequest teamUpdateRequest, User loginUser) {
        if (teamUpdateRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long id = teamUpdateRequest.getId();
        if (id == null || id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Team oldTeam = this.getById(id);
        if (oldTeam == null) {
            throw new BusinessException(ErrorCode.NULL_ERROR, "队伍不存在");
        }
        // 只有管理员或者队伍的创建者可以修改
        if (oldTeam.getUserId() != loginUser.getId() && !userService.isAdmin(loginUser)) {
            throw new BusinessException(ErrorCode.NO_AUTH);
        }
        TeamStatusEnum statusEnum = TeamStatusEnum.getEnumByValue(teamUpdateRequest.getStatus());
        if (statusEnum.equals(TeamStatusEnum.SECRET)) {
            if (StringUtils.isBlank(teamUpdateRequest.getPassword())) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "加密房间必须要设置密码");
            }
        }
        Team updateTeam = new Team();
        BeanUtils.copyProperties(teamUpdateRequest, updateTeam);
        return this.updateById(updateTeam);
    }

    @Override
    public boolean joinTeam(TeamJoinRequest teamJoinRequest, User loginUser) {
        if (teamJoinRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long teamId = teamJoinRequest.getTeamId();
        long userId = loginUser.getId();
        Team team = getTeamById(teamId);
        // 前置非并发校验（过期、私有、密码）无锁
        Date expireTime = team.getExpireTime();
        if (expireTime != null && expireTime.before(new Date())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "队伍已过期");
        }
        TeamStatusEnum teamStatusEnum = TeamStatusEnum.getEnumByValue(team.getStatus());
        if (TeamStatusEnum.PRIVATE.equals(teamStatusEnum)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "禁止加入私有队伍");
        }
        String password = teamJoinRequest.getPassword();
        if (TeamStatusEnum.SECRET.equals(teamStatusEnum)) {
            if (StringUtils.isBlank(password) || !password.equals(team.getPassword())) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码错误");
            }
        }

        // 优化:双细粒度锁用户锁 + 队伍锁
        RLock userLock = redissonClient.getLock("cooperate:join:user:" + userId);
        RLock teamLock = redissonClient.getLock("cooperate:join:team:" + teamId);
        boolean userGot = false;
        boolean teamGot = false;
        try {

            userGot = userLock.tryLock(3, 10, TimeUnit.SECONDS);
            if (!userGot) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "加入队伍排队繁忙，请重试");
            teamGot = teamLock.tryLock(3, 10, TimeUnit.SECONDS);
            if (!teamGot) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "当前队伍加入人数较多，请稍后");

            // 加锁后校验用户加入队伍数
            long hasJoinNum = userTeamService.count(new QueryWrapper<UserTeam>().eq("userId", userId));
            if (hasJoinNum > 5) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "最多创建和加入 5 个队伍");
            }
            //判断用户是否已经加入该队伍
            long hasUserJoinTeam = userTeamService.count(new QueryWrapper<UserTeam>().eq("userId", userId).eq("teamId", teamId));
            if (hasUserJoinTeam > 0) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户已加入该队伍");
            }
            //判断该队伍是否已满
            long teamHasJoinNum = this.countTeamUserByTeamId(teamId);
            if (teamHasJoinNum >= team.getMaxNum()) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "队伍已满");
            }
            // 入库
            UserTeam userTeam = new UserTeam();
            userTeam.setUserId(userId);
            userTeam.setTeamId(teamId);
            userTeam.setJoinTime(new Date());
            return userTeamService.save(userTeam);
        } catch (InterruptedException e) {
            log.error("加入队伍加锁异常", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "系统繁忙，加入失败");
        } finally {
            // 释放自己的锁
            if (userGot && userLock.isHeldByCurrentThread()) userLock.unlock();
            if (teamGot && teamLock.isHeldByCurrentThread()) teamLock.unlock();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean quitTeam(TeamQuitRequest teamQuitRequest, User loginUser) {
        if (teamQuitRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long teamId = teamQuitRequest.getTeamId();
        long userId = loginUser.getId();

        // 锁：同一队伍、同一时间只能一个人退出
        RLock lock = redissonClient.getLock("cooperate:quit_team:" + teamId);
        boolean gotLock = false;

        try {
            // 上锁
            gotLock = lock.tryLock(3, 10, TimeUnit.SECONDS);
            if (!gotLock) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "操作频繁，请稍后重试");
            }


            Team team = getTeamById(teamId);
            UserTeam queryUserTeam = new UserTeam();
            queryUserTeam.setTeamId(teamId);
            queryUserTeam.setUserId(userId);
            QueryWrapper<UserTeam> queryWrapper = new QueryWrapper<>(queryUserTeam);
            long count = userTeamService.count(queryWrapper);
            if (count == 0) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "未加入队伍");
            }
            long teamHasJoinNum = this.countTeamUserByTeamId(teamId);

            // 队伍只剩一人，解散
            if (teamHasJoinNum == 1) {
                this.removeById(teamId);
            } else {
                // 是队长
                if (team.getUserId() == userId) {
                    QueryWrapper<UserTeam> userTeamQueryWrapper = new QueryWrapper<>();
                    userTeamQueryWrapper.eq("teamId", teamId);
                    userTeamQueryWrapper.last("order by id asc limit 2");
                    List<UserTeam> userTeamList = userTeamService.list(userTeamQueryWrapper);
                    if (CollectionUtils.isEmpty(userTeamList) || userTeamList.size() <= 1) {
                        throw new BusinessException(ErrorCode.SYSTEM_ERROR);
                    }
                    UserTeam nextUserTeam = userTeamList.get(1);
                    Long nextTeamLeaderId = nextUserTeam.getUserId();
                    Team updateTeam = new Team();
                    updateTeam.setId(teamId);
                    updateTeam.setUserId(nextTeamLeaderId);
                    boolean result = this.updateById(updateTeam);
                    if (!result) {
                        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "更新队伍队长失败");
                    }
                }
            }
            return userTeamService.remove(queryWrapper);

        } catch (InterruptedException e) {
            log.error("quitTeam lock error", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "系统繁忙");
        } finally {
            // 释放锁
            if (gotLock && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteTeam(long id, User loginUser) {
        // 校验队伍是否存在
        Team team = getTeamById(id);
        long teamId = team.getId();
        // 校验你是不是队伍的队长
        if (team.getUserId() != loginUser.getId()) {
            throw new BusinessException(ErrorCode.NO_AUTH, "无访问权限");
        }
        // 移除所有加入队伍的关联信息
        QueryWrapper<UserTeam> userTeamQueryWrapper = new QueryWrapper<>();
        userTeamQueryWrapper.eq("teamId", teamId);
        boolean result = userTeamService.remove(userTeamQueryWrapper);
        if (!result) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "删除队伍关联信息失败");
        }
        // 删除队伍
        return this.removeById(teamId);
    }

    /**
     * 根据 id 获取队伍信息
     *
     * @param teamId
     * @return
     */
    private Team getTeamById(Long teamId) {
        if (teamId == null || teamId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Team team = this.getById(teamId);
        if (team == null) {
            throw new BusinessException(ErrorCode.NULL_ERROR, "队伍不存在");
        }
        return team;
    }

    /**
     * 获取某队伍当前人数
     *
     * @param teamId
     * @return
     */
    private long countTeamUserByTeamId(long teamId) {
        QueryWrapper<UserTeam> userTeamQueryWrapper = new QueryWrapper<>();
        userTeamQueryWrapper.eq("teamId", teamId);
        return userTeamService.count(userTeamQueryWrapper);
    }
}




