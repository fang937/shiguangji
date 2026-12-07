# Apifox 接口文档使用说明

本目录提供 OpenAPI 3.0.3 规范，可直接导入 Apifox / Postman / Swagger UI。

| 文件 | 用途 |
| --- | --- |
| `openapi.yaml` | 推荐导入，可读性好 |
| `openapi.json` | 等价 JSON，便于脚本处理 |

规范已通过 `@apidevtools/swagger-parser` 校验（48 个路径、33 个数据模型）。

---

## 一、导入 Apifox

1. 打开 Apifox → 选择项目 → **项目设置 → 导入数据**；
2. 选择 **OpenAPI / Swagger**；
3. 上传 `openapi.yaml`（或填写在线地址）；
4. 导入模式选择 **增量更新**，目录选择新建「AI 智能行程协同」；
5. 导入完成后，在「环境管理」新增环境：

| 变量名 | 值 | 说明 |
| --- | --- | --- |
| `baseUrl` | `http://localhost:8080` | 后端地址（真机调试改为局域网 IP） |
| `token` | 登录接口返回 | 请求头 `satoken` |

6. 在环境变量里把 `token` 设为「动态值」，用登录接口的后置操作自动写入。

### 登录后自动保存 token（Apifox 后置脚本）

在「手机验证码登录」接口的 **后置操作 → 自定义脚本** 中加入：

```js
const json = pm.response.json();
if (json.code === 200 && json.data && json.data.token) {
  pm.environment.set('token', json.data.token);
  pm.test('登录成功', () => pm.expect(json.data.token).to.be.a('string'));
}
```

演示模式下验证码由 `POST /api/auth/send-code` 直接返回（`data.devCode`），
可再加一段前置脚本自动填入：

```js
// 登录接口的前置脚本：先请求验证码并写入请求体
const phone = pm.environment.get('phone') || '13800000000';
const res = pm.sendRequest({
  url: pm.environment.get('baseUrl') + '/api/auth/send-code',
  method: 'POST',
  header: { 'Content-Type': 'application/json' },
  body: { mode: 'raw', raw: JSON.stringify({ phone }) }
});
const body = res.json();
pm.request.body.update(JSON.stringify({ phone, code: body.data.devCode }));
```

> 管理员账号：`13800000000`（首次启动由 `db/data.sql` 初始化）。

---

## 二、鉴权与响应约定

- 除 `POST /api/auth/send-code`、`POST /api/auth/login`、`GET /api/health` 外，
  所有接口都需要请求头：

```
satoken: {{token}}
```

- **业务错误同样返回 HTTP 200**，需判断响应体 `code`：

| code | 含义 |
| --- | --- |
| 200 | 成功 |
| 400 | 参数校验失败 / 业务校验失败 |
| 401 | 未登录或 token 过期 |
| 403 | 无权限（越权查看好友行程、普通用户访问后台等） |
| 500 | 服务器内部错误 |

- 日期时间统一使用 `yyyy-MM-ddTHH:mm:ss`（Java `LocalDateTime` 默认序列化格式），
  日期使用 `yyyy-MM-dd`。

---

## 三、推荐联调顺序（Apifox 自动化测试）

1. `认证 / 发送验证码` → `认证 / 登录`（保存 token）
2. `待办 / 新建待办` → `待办 / 分页查询` → `待办 / 完成`
3. `AI / 解析文本` → `AI / 解析并创建待办`
4. `行程 / 新建行程` → `行程 / AI 排程建议` → `行程 / 确认排程`
5. `好友 / 发起申请` → 另一个账号登录 → `好友 / 同意申请`
6. `授权 / 发起授权（level=1）` → `授权 / 好友忙闲视图`（验证 masked=true）
   → 再次授权 level=2 → `授权 / 好友完整行程`（验证备注为空）
7. `分享 / 生成链接` → `分享 / 解析` → `分享 / 单向复制`
8. `通知抓取 / 上报读取` → `通知抓取 / 记录自查` → `通知抓取 / 清空`
9. `管理后台 / 数据看板` → `管理后台 / 访问日志`

多账号测试建议在 Apifox 环境里准备 `tokenA` / `tokenB` 两个变量，分别用不同手机号登录。

---

## 四、Mock 说明

- 所有成功响应已内嵌示例（`example`），Apifox 可直接生成 Mock；
- 需要真实 AI 能力时，在后端配置 `DEEPSEEK_API_KEY`；未配置时走本地规则解析，
  返回结构一致，便于前端联调；
- 地图接口 `GET /api/map/geocode`、`GET /api/map/regeo` 在未配置 `AMAP_KEY` 时
  `data=null`，客户端应允许手动填写经纬度。

---

## 五、重新生成规范

当接口变更时，同步修改后端注解与 `docs/apifox` 下的规范。生成脚本思路：

1. 按 Controller/DTO 字段更新 `paths` 与 `components.schemas`；
2. 校验：`npx @apidevtools/swagger-parser` 或 `redocly lint openapi.yaml`；
3. 导出 YAML/JSON 后重新导入 Apifox（增量更新，保留原有用例）。
