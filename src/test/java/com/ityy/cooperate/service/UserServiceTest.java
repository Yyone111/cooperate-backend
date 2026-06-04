package com.ityy.cooperate.service;

import com.ityy.cooperate.model.domain.User;
import org.junit.Assert;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.List;

/**
 * 用户服务测试
 *
 */
@SpringBootTest
public class UserServiceTest {

    @Resource
    private UserService userService;

    @Test
    public void testAddUser() {
        User user = new User();
        user.setUserAccount("123");
        user.setAvatarUrl("https://example.com/avatar.png");
        user.setGender(0);
        user.setUserPassword("xxx");
        user.setPhone("123");
        user.setEmail("456");
        boolean result = userService.save(user);
        System.out.println(user.getId());
        Assertions.assertTrue(result);
    }

    @Test
    public void testUpdateUser() {
        User user = new User();
        user.setId(1L);
        user.setUsername("testUser");
        user.setUserAccount("123");
        user.setAvatarUrl("https://example.com/avatar.png");
        user.setGender(0);
        user.setUserPassword("xxx");
        user.setPhone("123");
        user.setEmail("456");
        boolean result = userService.updateById(user);
        Assertions.assertTrue(result);
    }

    @Test
    public void testDeleteUser() {
        boolean result = userService.removeById(1L);
        Assertions.assertTrue(result);
    }

    @Test
    public void testGetUser() {
        User user = userService.getById(1L);
        Assertions.assertNotNull(user);
    }

    @Test
    void userRegister() {
        String userAccount = "testuser";
        String userPassword = "12345678";
        String checkPassword = "12345678";
        String code = "1";
        long result = userService.userRegister(userAccount, "test", userPassword, checkPassword, code);
        Assertions.assertEquals(-1, result);
        userAccount = "ityy";
        result = userService.userRegister(userAccount, "test", userPassword, checkPassword, code);
        Assertions.assertEquals(-1, result);
        userAccount = "testuser";
        userPassword = "123456";
        result = userService.userRegister(userAccount, "test", userPassword, checkPassword, code);
        Assertions.assertEquals(-1, result);
        userAccount = "yy";
        userPassword = "12345678";
        result = userService.userRegister(userAccount, "test", userPassword, checkPassword, code);
        Assertions.assertEquals(-1, result);
        checkPassword = "123456789";
        result = userService.userRegister(userAccount, "test", userPassword, checkPassword, code);
        Assertions.assertEquals(-1, result);
        userAccount = "testUser";
        checkPassword = "12345678";
        result = userService.userRegister(userAccount, "test", userPassword, checkPassword, code);
        Assertions.assertEquals(-1, result);
        userAccount = "testuser";
        result = userService.userRegister(userAccount, "test", userPassword, checkPassword, code);
        Assertions.assertEquals(-1, result);
    }


}