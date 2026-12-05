package cn.iocoder.yudao.module.mate.service.file;

/**
 * M8 图片上传的本地存储。
 *
 * <p>为什么不复用底座 {@code FileService}：底座要求 {@code infra_file_config} 里有一条 master 配置，
 * 而本地库没有；为了一个"用户传头像/动态图"的接口去改底座配置数据，代价和风险都偏高。
 * 这里直接落盘 + 通过 mate 自己的公开接口读回，不依赖底座、不需要建表。</p>
 */
public interface FileStorageService {

    /**
     * 保存上传的图片，返回可直接放进 {@code <img src>} 的相对地址。
     *
     * @param content      文件内容，不能为空
     * @param originalName 原始文件名，只用来取扩展名和回显，不参与落盘路径
     * @return 落盘结果
     */
    StoredFile store(byte[] content, String originalName);

    /**
     * 读取已上传的文件。
     *
     * @param filename 落盘文件名（UUID + 扩展名）
     * @return 文件内容；文件名不合法或文件不存在时返回 {@code null}
     */
    FileContent read(String filename);

    record StoredFile(String url, String name, long size) {
    }

    record FileContent(byte[] content, String contentType) {
    }
}
