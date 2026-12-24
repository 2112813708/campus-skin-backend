package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.AuthTokenService;
import com.gk.study.service.AdminPermissionService;
import com.gk.study.service.LegalService;
import com.gk.study.service.UserService;
import com.gk.study.service.VerificationCodeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import com.gk.study.utils.FileUploadUtils;
import com.gk.study.utils.AuthCookieUtils;
import com.gk.study.utils.IpUtils;
import com.gk.study.utils.PasswordUtils;
import com.gk.study.permission.DataScope;
import com.gk.study.utils.DataScopeUtils;
/**
 * @author Administrator
 * @email 123456@qq.com
 */
@RestController
@RequestMapping("/user")
public class UserController {

    private final static Logger logger = LoggerFactory.getLogger(UserController.class);

    private static final int MAX_FAIL_TIMES = 5;
    private static final long LOCK_MILLIS = 10 * 60 * 1000L;
    private final Map<String, Integer> failCount = new HashMap<>();
    private final Map<String, Long> lockUntil = new HashMap<>();

    @Autowired
    UserService userService;

    @Autowired
    AuthTokenService authTokenService;

    @Autowired
    VerificationCodeService verificationCodeService;

    @Autowired
    LegalService legalService;

    @Autowired
    AdminPermissionService adminPermissionService;

    @Value("${File.uploadPath}")
    private String uploadPath;

    @Value("${auth.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${auth.refresh-token-days:7}")
    private int refreshTokenDays;

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(String keyword, HttpServletRequest request){
        DataScope dataScope = DataScopeUtils.getScope(request);
        List<User> list = userService.getUserList(
                keyword, dataScope, DataScopeUtils.getOperatorId(request));
        for (User user : list) {
            hideSecret(user);
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @RequestMapping(value = "/detail", method = RequestMethod.GET)
    public APIResponse detail(String userId, HttpServletRequest request){
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        User adminUser = userService.getUserByToken(request.getHeader("ADMINTOKEN"));
        boolean isAdmin = adminUser != null && String.valueOf(User.AdminUser).equals(adminUser.getRole());
        if (loginUser == null && adminUser == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        if (!isAdmin && (loginUser == null || userId == null || !loginUser.getId().equals(userId))) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        User user =  userService.getUserDetail(userId);
        hideSecret(user);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", user);
    }

    /**
     * 校验当前 Token 是否有效，用于前端启动时清理过期登录态。
     */
    @RequestMapping(value = "/current", method = RequestMethod.GET)
    public APIResponse current(HttpServletRequest request){
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "登录已过期");
        }
        hideSecret(user);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", user);
    }

    // 后台用户登录
    @RequestMapping(value = "/login", method = RequestMethod.POST)
    public APIResponse login(User user, HttpServletRequest request, HttpServletResponse response){
        String key = "admin_" + IpUtils.getIpAddr(request) + "_" + user.getUsername();
        if (isLocked(key)) {
            return new APIResponse(ResponeCode.FAIL, "尝试次数过多，请10分钟后再试");
        }
        User responseUser =  userService.getAdminUser(user.getUsername(), user.getPassword());
        if(responseUser != null) {
            clearFail(key);
            userService.clearToken(responseUser.getId());
            String accessToken = authTokenService.issueAccessToken(responseUser, request);
            String refreshToken = authTokenService.issueRefreshToken(responseUser, request);
            AuthCookieUtils.addRefreshCookie(response, "admin", refreshToken, cookieSecure, refreshTokenDays);
            responseUser.setToken(accessToken);
            responseUser.setPassword(null);
            responseUser.setAdminPermissions(new ArrayList<>(
                    adminPermissionService.getPermissions(responseUser.getAdminRole())));
            return new APIResponse(ResponeCode.SUCCESS, "查询成功", responseUser);
        }else {
            recordFail(key);
            return new APIResponse(ResponeCode.FAIL, "用户名或密码错误");
        }
    }

    // 普通用户登录
    @RequestMapping(value = "/userLogin", method = RequestMethod.POST)
    public APIResponse userLogin(User user, HttpServletRequest request, HttpServletResponse response){
        String key = "user_" + IpUtils.getIpAddr(request) + "_" + user.getUsername();
        if (isLocked(key)) {
            return new APIResponse(ResponeCode.FAIL, "尝试次数过多，请10分钟后再试");
        }
        User responseUser =  userService.getNormalUser(user.getUsername(), user.getPassword());
        if(responseUser != null) {
            clearFail(key);
            userService.clearToken(responseUser.getId());
            String accessToken = authTokenService.issueAccessToken(responseUser, request);
            String refreshToken = authTokenService.issueRefreshToken(responseUser, request);
            AuthCookieUtils.addRefreshCookie(response, "user", refreshToken, cookieSecure, refreshTokenDays);
            responseUser.setToken(accessToken);
            responseUser.setPassword(null);
            return new APIResponse(ResponeCode.SUCCESS, "查询成功", responseUser);
        }else {
            recordFail(key);
            return new APIResponse(ResponeCode.FAIL, "用户名或密码错误");
        }
    }

    // 普通用户注册
    @RequestMapping(value = "/userRegister", method = RequestMethod.POST)
    @Transactional
    public APIResponse userRegister(User user,
                                    @RequestParam String verificationCode,
                                    @RequestParam(defaultValue = "") String agreementVersion,
                                    HttpServletRequest request) throws IOException {

        if (!StringUtils.isEmpty(user.getUsername())
                && !StringUtils.isEmpty(user.getPassword())
                && !StringUtils.isEmpty(user.getRePassword())) {
            if (user.getPassword().length() < 6 || user.getPassword().length() > 32) {
                return new APIResponse(ResponeCode.FAIL, "密码长度需为6-32位");
            }
            // 查重
            if(userService.getUserByUserName(user.getUsername().trim()) != null) {
                return new APIResponse(ResponeCode.FAIL, "用户名重复");
            }
            // 验证密码
            if(!user.getPassword().equals(user.getRePassword())) {
                return new APIResponse(ResponeCode.FAIL, "密码不一致");
            }
            if (StringUtils.isEmpty(agreementVersion)) {
                return new APIResponse(ResponeCode.FAIL, "请先阅读并同意用户协议和隐私政策");
            }
            try {
                verificationCodeService.verifyAndConsume(
                        "REGISTER", "EMAIL", user.getUsername().trim(), verificationCode);
            } catch (IllegalArgumentException e) {
                return new APIResponse(ResponeCode.FAIL, e.getMessage());
            }
            // 设置密码
            user.setPassword(PasswordUtils.encode(user.getPassword()));
            String avatar = saveAvatar(user);
            if(!StringUtils.isEmpty(avatar)) {
                user.avatar = avatar;
            }
            // 设置角色
            user.setRole(String.valueOf(User.NormalUser));
            // 设置状态
            user.setStatus("0");
            user.setCreateTime(String.valueOf(System.currentTimeMillis()));
            if (StringUtils.isEmpty(user.getEmail())) {
                user.setEmail(user.getUsername().trim());
            }

            userService.createUser(user);
            legalService.recordConsent(Long.parseLong(user.getId()), "PRIVACY",
                    agreementVersion, IpUtils.getIpAddr(request), request.getHeader("User-Agent"));
            legalService.recordConsent(Long.parseLong(user.getId()), "USER_AGREEMENT",
                    agreementVersion, IpUtils.getIpAddr(request), request.getHeader("User-Agent"));
            return new APIResponse(ResponeCode.SUCCESS, "创建成功");
        }
        return new APIResponse(ResponeCode.FAIL, "创建失败");
    }

    @RequestMapping(value = "/resetPassword", method = RequestMethod.POST)
    @Transactional
    public APIResponse resetPassword(@RequestParam String email,
                                     @RequestParam String verificationCode,
                                     @RequestParam String newPassword) {
        if (!StringUtils.hasText(email) || !StringUtils.hasText(verificationCode)
                || newPassword == null || newPassword.length() < 6 || newPassword.length() > 32) {
            return new APIResponse(ResponeCode.FAIL, "邮箱、验证码或新密码格式不正确");
        }
        User user = userService.getUserByUserName(email.trim());
        if (user == null || !String.valueOf(User.NormalUser).equals(user.getRole())) {
            return new APIResponse(ResponeCode.FAIL, "账号不存在");
        }
        try {
            verificationCodeService.verifyAndConsume(
                    "RESET_PASSWORD", "EMAIL", email.trim(), verificationCode);
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
        user.setPassword(PasswordUtils.encode(newPassword));
        userService.updateUser(user);
        authTokenService.revokeAllForUser(Long.parseLong(user.getId()));
        userService.clearToken(user.getId());
        return new APIResponse(ResponeCode.SUCCESS, "密码已重置");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/adminResetPassword", method = RequestMethod.POST)
    @Transactional
    public APIResponse adminResetPassword(@RequestParam String userId,
                                          @RequestParam String newPassword) {
        if (!StringUtils.hasText(userId) || newPassword == null
                || newPassword.length() < 6 || newPassword.length() > 32) {
            return new APIResponse(ResponeCode.FAIL, "用户或新密码格式不正确");
        }
        User target = userService.getUserDetail(userId);
        if (target == null) {
            return new APIResponse(ResponeCode.FAIL, "用户不存在");
        }
        if (String.valueOf(User.AdminUser).equals(target.getRole())) {
            return new APIResponse(ResponeCode.FAIL, "管理员密码请由本人修改");
        }
        target.setPassword(PasswordUtils.encode(newPassword));
        userService.updateUser(target);
        authTokenService.revokeAllForUser(Long.parseLong(target.getId()));
        userService.clearToken(target.getId());
        return new APIResponse(ResponeCode.SUCCESS, "密码已重置");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(User user) throws IOException {

        if (!StringUtils.isEmpty(user.getUsername()) && !StringUtils.isEmpty(user.getPassword())) {
            // 查重
            if(userService.getUserByUserName(user.getUsername()) != null) {
                return new APIResponse(ResponeCode.FAIL, "用户名重复");
            }
            // 设置密码
            user.setPassword(PasswordUtils.encode(user.getPassword()));
            user.setCreateTime(String.valueOf(System.currentTimeMillis()));
            if (StringUtils.isEmpty(user.getRole())) {
                user.setRole(String.valueOf(User.NormalUser));
            }
            if (StringUtils.isEmpty(user.getStatus())) {
                user.setStatus("0");
            }

            String avatar = saveAvatar(user);
            if(!StringUtils.isEmpty(avatar)) {
                user.avatar = avatar;
            }
            userService.createUser(user);
            return new APIResponse(ResponeCode.SUCCESS, "创建成功");
        }
        return new APIResponse(ResponeCode.FAIL, "创建失败");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    @Transactional(rollbackFor = Exception.class)
    public APIResponse delete(@RequestParam("ids") String ids){
        if (ids == null || ids.trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "请选择要删除的用户");
        }
        System.out.println("ids===" + ids);
        // 批量删除
        String[] arr = ids.split(",");
        for (String id : arr) {
            if (!id.trim().isEmpty()) {
                userService.deleteUser(id.trim());
            }
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(User user) throws IOException {
        // update不能修改密码，故置空
        user.setPassword(null);
        user.setToken(null);
        String avatar = saveAvatar(user);
        if(!StringUtils.isEmpty(avatar)) {
            user.avatar = avatar;
        }
        userService.updateUser(user);
        if ("1".equals(user.getStatus()) && user.getId() != null) {
            authTokenService.revokeAllForUser(Long.parseLong(user.getId()));
            userService.clearToken(user.getId());
        }
        System.out.println(user);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }


    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/updateUserInfo", method = RequestMethod.POST)
    @Transactional
    public APIResponse updateUserInfo(User user, HttpServletRequest request) throws IOException {
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        if (loginUser == null || user.getId() == null || !loginUser.getId().equals(user.getId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        User tmpUser =  userService.getUserDetail(user.getId());
        if(tmpUser.getRole().equals(String.valueOf(User.NormalUser))){
            // username和password不能改，故置空
            user.setUsername(null);
            user.setPassword(null);
            user.setRole(String.valueOf(User.NormalUser));
            user.setToken(null);
            user.setStatus(null);
            String avatar = saveAvatar(user);
            if(!StringUtils.isEmpty(avatar)) {
                user.avatar = avatar;
            }
            userService.updateUser(user);
            return new APIResponse(ResponeCode.SUCCESS, "更新成功");
        }else {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/updatePwd", method = RequestMethod.POST)
    @Transactional
    public APIResponse updatePwd(HttpServletRequest request, String userId, String password, String newPassword) throws IOException {
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        if (loginUser == null || userId == null || !loginUser.getId().equals(userId)) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        User user =  userService.getUserDetail(userId);
        if(user.getRole().equals(String.valueOf(User.NormalUser))) {
            if(PasswordUtils.matches(password, user.getPassword())){
                if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 32) {
                    return new APIResponse(ResponeCode.FAIL, "新密码长度需为6-32位");
                }
                user.setPassword(PasswordUtils.encode(newPassword));
                userService.updateUser(user);
                authTokenService.revokeAllForUser(Long.parseLong(userId));
                userService.clearToken(userId);
            }else {
                return new APIResponse(ResponeCode.FAIL, "原密码错误");
            }
            return new APIResponse(ResponeCode.SUCCESS, "更新成功");
        }else {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }

    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/logout", method = RequestMethod.POST)
    public APIResponse logout(HttpServletRequest request, HttpServletResponse response){
        authTokenService.revokeAccessToken(request.getHeader("TOKEN"));
        authTokenService.revokeRefreshToken(AuthCookieUtils.readRefreshToken(request, "user"));
        AuthCookieUtils.clearRefreshCookie(response, "user", cookieSecure);
        return new APIResponse(ResponeCode.SUCCESS, "退出成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/adminLogout", method = RequestMethod.POST)
    public APIResponse adminLogout(HttpServletRequest request, HttpServletResponse response){
        authTokenService.revokeAccessToken(request.getHeader("ADMINTOKEN"));
        authTokenService.revokeRefreshToken(AuthCookieUtils.readRefreshToken(request, "admin"));
        AuthCookieUtils.clearRefreshCookie(response, "admin", cookieSecure);
        return new APIResponse(ResponeCode.SUCCESS, "退出成功");
    }

    public String saveAvatar(User user) throws IOException {
        MultipartFile file = user.getAvatarFile();
        String newFileName = FileUploadUtils.saveImage(file, uploadPath, "avatar");
        if (!StringUtils.isEmpty(newFileName)) {
            user.avatar = newFileName;
        }
        return newFileName;
    }

    private void hideSecret(User user) {
        if (user == null) {
            return;
        }
        user.setPassword(null);
        user.setRePassword(null);
        user.setToken(null);
    }

    private boolean isLocked(String key) {
        Long until = lockUntil.get(key);
        return until != null && until > System.currentTimeMillis();
    }

    private void recordFail(String key) {
        Integer count = failCount.getOrDefault(key, 0);
        count++;
        failCount.put(key, count);
        if (count >= MAX_FAIL_TIMES) {
            lockUntil.put(key, System.currentTimeMillis() + LOCK_MILLIS);
            failCount.remove(key);
        }
    }

    private void clearFail(String key) {
        failCount.remove(key);
        lockUntil.remove(key);
    }
}
