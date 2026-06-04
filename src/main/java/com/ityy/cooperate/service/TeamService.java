package com.ityy.cooperate.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ityy.cooperate.model.domain.Team;
import com.ityy.cooperate.model.domain.User;
import com.ityy.cooperate.model.dto.TeamQuery;
import com.ityy.cooperate.model.request.TeamJoinRequest;
import com.ityy.cooperate.model.request.TeamQuitRequest;
import com.ityy.cooperate.model.request.TeamUpdateRequest;
import com.ityy.cooperate.model.vo.TeamUserVO;

/**
 * 队伍服务
 *
 */
public interface TeamService extends IService<Team> {

    /**
     * 创建队伍
     *
     * @param team
     * @param loginUser
     * @return
     */
    long addTeam(Team team, User loginUser);

    /**
     * 搜索队伍（分页）
     *
     * @param teamQuery  查询条件（含 pageNum/pageSize，默认第1页每页10条）
     * @param isAdmin    是否为管理员
     * @return
     */
    Page<TeamUserVO> listTeams(TeamQuery teamQuery, boolean isAdmin);


    /**
     * 更新队伍
     *
     * @param teamUpdateRequest
     * @param loginUser
     * @return
     */
    boolean updateTeam(TeamUpdateRequest teamUpdateRequest, User loginUser);

    /**
     * 加入队伍
     *
     * @param teamJoinRequest
     * @return
     */
    boolean joinTeam(TeamJoinRequest teamJoinRequest, User loginUser);

    /**
     * 退出队伍
     *
     * @param teamQuitRequest
     * @param loginUser
     * @return
     */
    boolean quitTeam(TeamQuitRequest teamQuitRequest, User loginUser);


    /**
     * 删除（解散）队伍
     *
     * @param id
     * @param loginUser
     * @return
     */
    boolean deleteTeam(long id, User loginUser);
}
