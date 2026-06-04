package com.ityy.cooperate.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ityy.cooperate.common.BaseResponse;
import com.ityy.cooperate.common.DeleteRequest;
import com.ityy.cooperate.common.ErrorCode;
import com.ityy.cooperate.common.ResultUtils;
import com.ityy.cooperate.exception.BusinessException;
import com.ityy.cooperate.model.domain.Team;
import com.ityy.cooperate.model.domain.User;
import com.ityy.cooperate.model.domain.UserTeam;
import com.ityy.cooperate.model.dto.TeamQuery;
import com.ityy.cooperate.model.request.TeamAddRequest;
import com.ityy.cooperate.model.request.TeamJoinRequest;
import com.ityy.cooperate.model.request.TeamQuitRequest;
import com.ityy.cooperate.model.request.TeamUpdateRequest;
import com.ityy.cooperate.model.vo.TeamUserVO;
import com.ityy.cooperate.service.TeamService;
import com.ityy.cooperate.service.UserService;
import com.ityy.cooperate.service.UserTeamService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 队伍接口
 *
 */
@RestController
@RequestMapping("/team")
@CrossOrigin(origins = {"http://localhost:3000"})
@Slf4j
public class TeamController {

    @Resource
    private UserService userService;

    @Resource
    private TeamService teamService;

    @Resource
    private UserTeamService userTeamService;

    @PostMapping("/add")
    public BaseResponse<Long> addTeam(@RequestBody TeamAddRequest teamAddRequest, HttpServletRequest request) {
        if (teamAddRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        Team team = new Team();
        BeanUtils.copyProperties(teamAddRequest, team);
        long teamId = teamService.addTeam(team, loginUser);
        return ResultUtils.success(teamId);
    }

    @PostMapping("/update")
    public BaseResponse<Boolean> updateTeam(@RequestBody TeamUpdateRequest teamUpdateRequest, HttpServletRequest request) {
        if (teamUpdateRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        boolean result = teamService.updateTeam(teamUpdateRequest, loginUser);
        if (!result) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "更新失败");
        }
        return ResultUtils.success(true);
    }

    @GetMapping("/get")
    public BaseResponse<Team> getTeamById(long id) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Team team = teamService.getById(id);
        if (team == null) {
            throw new BusinessException(ErrorCode.NULL_ERROR);
        }
        return ResultUtils.success(team);
    }

    @GetMapping("/list")
    public BaseResponse<Page<TeamUserVO>> listTeams(TeamQuery teamQuery, HttpServletRequest request) {
        if (teamQuery == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        boolean isAdmin = userService.isAdmin(request);
        // 1、分页查询队伍信息
        Page<TeamUserVO> teamPage = teamService.listTeams(teamQuery, isAdmin);
        List<TeamUserVO> teamList = teamPage.getRecords();

        if (CollectionUtils.isEmpty(teamList)) {
            return ResultUtils.success(teamPage);
        }

        fillJoinInfo(teamList, request);
        teamPage.setRecords(teamList);
        return ResultUtils.success(teamPage);
    }

    @PostMapping("/join")
    public BaseResponse<Boolean> joinTeam(@RequestBody TeamJoinRequest teamJoinRequest, HttpServletRequest request) {
        if (teamJoinRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        boolean result = teamService.joinTeam(teamJoinRequest, loginUser);
            return ResultUtils.success(result);
    }

    @PostMapping("/quit")
    public BaseResponse<Boolean> quitTeam(@RequestBody TeamQuitRequest teamQuitRequest, HttpServletRequest request) {
        if (teamQuitRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        boolean result = teamService.quitTeam(teamQuitRequest, loginUser);
        return ResultUtils.success(result);
    }

    @PostMapping("/delete")
    public BaseResponse<Boolean> deleteTeam(@RequestBody DeleteRequest deleteRequest, HttpServletRequest request) {
        if (deleteRequest == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        long id = deleteRequest.getId();
        User loginUser = userService.getLoginUser(request);
        boolean result = teamService.deleteTeam(id, loginUser);
        if (!result) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "删除失败");
        }
        return ResultUtils.success(true);
    }


    /**
     * 获取我创建的队伍
     *
     * @param teamQuery
     * @param request
     * @return
     */
    @GetMapping("/list/my/create")
    public BaseResponse<List<TeamUserVO>> listMyCreateTeams(TeamQuery teamQuery, HttpServletRequest request) {
        if (teamQuery == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        teamQuery.setUserId(loginUser.getId());
        List<TeamUserVO> teamList = teamService.listTeams(teamQuery, true).getRecords();
        fillJoinInfo(teamList, request);
        return ResultUtils.success(teamList);
    }


    /**
     * 获取我加入的队伍
     */
    @GetMapping("/list/my/join")
    public BaseResponse<List<TeamUserVO>> listMyJoinTeams(TeamQuery teamQuery, HttpServletRequest request) {
        if (teamQuery == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        QueryWrapper<UserTeam> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userId", loginUser.getId());
        List<UserTeam> userTeamList = userTeamService.list(queryWrapper);
        Map<Long, List<UserTeam>> listMap = userTeamList.stream()
                .collect(Collectors.groupingBy(UserTeam::getTeamId));
        List<Long> idList = new ArrayList<>(listMap.keySet());
        teamQuery.setIdList(idList);
        List<TeamUserVO> teamList = teamService.listTeams(teamQuery, true).getRecords();
        fillJoinInfo(teamList, request);
        return ResultUtils.success(teamList);
    }

    /**
     * ★ 填充 hasJoin 和 hasJoinNum（公共方法）
     */
    private void fillJoinInfo(List<TeamUserVO> teamList, HttpServletRequest request) {
        if (CollectionUtils.isEmpty(teamList)) return;

        List<Long> teamIdList = teamList.stream().map(TeamUserVO::getId).collect(Collectors.toList());

        // 标记当前用户已加入的队伍
        try {
            User loginUser = userService.getLoginUser(request);
            QueryWrapper<UserTeam> qw = new QueryWrapper<>();
            qw.eq("userId", loginUser.getId());
            qw.in("teamId", teamIdList);
            // 查询出用户已加入的队伍，并把它们的队伍ID存起来
            Set<Long> joinedSet = userTeamService.list(qw).stream()
                    .map(UserTeam::getTeamId).collect(Collectors.toSet());// 转成 Set，方便快速判断是否包含
            teamList.forEach(t -> t.setHasJoin(joinedSet.contains(t.getId())));
        } catch (Exception ignored) {}

        // 统计每个队伍的人数
        QueryWrapper<UserTeam> qw = new QueryWrapper<>();
        qw.in("teamId", teamIdList);
        Map<Long, List<UserTeam>> teamIdMap = userTeamService.list(qw).stream().collect(Collectors.groupingBy(UserTeam::getTeamId));
        teamList.forEach(t -> t.setHasJoinNum(teamIdMap.getOrDefault(t.getId(), new ArrayList<>()).size()));
    }
}



























