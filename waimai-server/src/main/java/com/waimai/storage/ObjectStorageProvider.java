package com.waimai.storage;

/**
 * 可插拔云端对象存储提供方接口。
 *
 * <p>后续如需更换或新增七牛云、腾讯云 COS、MinIO、AWS S3 等对象存储，
 * 只需新增一个 {@code @Component} 实现本接口，并在 {@code .env} 中把
 * {@code STORAGE_PROVIDER} 切换为对应 {@link #providerName()} 即可，无需改动业务代码。
 */
public interface ObjectStorageProvider {

    /** 提供方唯一标识（与 waimai.storage.provider 匹配，如 "aliyun-oss"、"minio"、"tencent-cos"） */
    String providerName();

    /** 是否已启用且具备完整配置（未配密钥时返回 false，自动走本地兜底） */
    boolean isConfigured();

    /**
     * 上传字节流到对象存储。
     *
     * @param relativeKey 相对路径（如 {@code demo/dish-1.jpg} 或 {@code 20261205/abc.png}，不含前导斜杠）
     * @param content     文件内容
     * @param contentType MIME 类型
     * @return 可公开访问的完整线上 URL
     */
    String upload(String relativeKey, byte[] content, String contentType) throws Exception;

    /** 探测远端对象是否存在（用于幂等同步与线上访问前校验） */
    boolean exists(String relativeKey) throws Exception;

    /** 删除远端对象 */
    boolean delete(String relativeKey) throws Exception;

    /** 根据相对路径拼接线上公网访问 URL */
    String buildPublicUrl(String relativeKey);

    /** 返回对外可公开的基址信息（用于前端裂图回退本地匹配，不含任何密钥） */
    String publicDomain();

    /** 返回对象键前缀（如 {@code waimai/}） */
    String keyPrefix();
}
