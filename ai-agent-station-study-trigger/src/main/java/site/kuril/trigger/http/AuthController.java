package site.kuril.trigger.http;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.web.bind.annotation.*;
import site.kuril.api.response.LoginRequest;
import site.kuril.api.response.LoginResponse;
import site.kuril.api.response.RegisterRequest;
import site.kuril.api.response.Response;
import site.kuril.api.util.JwtUtil;
import site.kuril.infrastructure.dao.IAiUserDao;
import site.kuril.infrastructure.dao.po.AiUser;
import site.kuril.types.enums.ResponseCode;

import javax.annotation.Resource;
import java.time.LocalDateTime;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@CrossOrigin(origins = "*", maxAge = 3600)
public class AuthController {

    @Resource
    private IAiUserDao aiUserDao;

    @Resource
    private JwtUtil jwtUtil;

    @PostMapping("/register")
    public Response<LoginResponse> register(@RequestBody RegisterRequest request) {
        try {
            String username = request.getUsername();
            String password = request.getPassword();

            if (username == null || username.trim().isEmpty()) {
                return Response.<LoginResponse>builder()
                        .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                        .info("用户名不能为空")
                        .build();
            }
            if (password == null || password.length() < 6) {
                return Response.<LoginResponse>builder()
                        .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                        .info("密码至少6位")
                        .build();
            }

            // 检查用户名是否已存在
            AiUser existing = aiUserDao.queryByUsername(username.trim());
            if (existing != null) {
                return Response.<LoginResponse>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("用户名已存在")
                        .build();
            }

            // 创建用户
            AiUser user = AiUser.builder()
                    .username(username.trim())
                    .passwordHash(DigestUtils.sha256Hex(password))
                    .createTime(LocalDateTime.now())
                    .build();
            aiUserDao.insert(user);

            // 生成 token
            String token = jwtUtil.generateToken(user.getId(), user.getUsername());

            log.info("用户注册成功: username={}, userId={}", username, user.getId());
            return Response.<LoginResponse>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info("注册成功")
                    .data(LoginResponse.builder()
                            .token(token)
                            .username(user.getUsername())
                            .userId(user.getId())
                            .build())
                    .build();
        } catch (Exception e) {
            log.error("注册失败", e);
            return Response.<LoginResponse>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("注册失败: " + e.getMessage())
                    .build();
        }
    }

    @PostMapping("/login")
    public Response<LoginResponse> login(@RequestBody LoginRequest request) {
        try {
            String username = request.getUsername();
            String password = request.getPassword();

            if (username == null || username.trim().isEmpty() || password == null) {
                return Response.<LoginResponse>builder()
                        .code(ResponseCode.ILLEGAL_PARAMETER.getCode())
                        .info("用户名和密码不能为空")
                        .build();
            }

            AiUser user = aiUserDao.queryByUsername(username.trim());
            if (user == null) {
                return Response.<LoginResponse>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("用户名或密码错误")
                        .build();
            }

            if (!user.getPasswordHash().equals(DigestUtils.sha256Hex(password))) {
                return Response.<LoginResponse>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("用户名或密码错误")
                        .build();
            }

            String token = jwtUtil.generateToken(user.getId(), user.getUsername());

            log.info("用户登录成功: username={}, userId={}", username, user.getId());
            return Response.<LoginResponse>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info("登录成功")
                    .data(LoginResponse.builder()
                            .token(token)
                            .username(user.getUsername())
                            .userId(user.getId())
                            .build())
                    .build();
        } catch (Exception e) {
            log.error("登录失败", e);
            return Response.<LoginResponse>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("登录失败: " + e.getMessage())
                    .build();
        }
    }
}
