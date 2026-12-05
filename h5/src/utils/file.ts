// 文件小工具：把桥接层返回的 data URL 还原成 File，交给文件服务上传。

/** data:image/jpeg;base64,xxx → File；格式不合法返回 null */
export function dataUrlToFile(dataUrl: string, filename = 'photo.jpg'): File | null {
  const matched = /^data:([^;,]+);base64,(.*)$/.exec(dataUrl)
  if (!matched) return null
  const [, mime, base64] = matched
  try {
    const binary = atob(base64)
    const bytes = new Uint8Array(binary.length)
    for (let i = 0; i < binary.length; i++) {
      bytes[i] = binary.charCodeAt(i)
    }
    return new File([bytes], filename, { type: mime })
  } catch {
    return null
  }
}
