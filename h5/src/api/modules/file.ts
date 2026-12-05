// 图片上传：走底座文件服务（后端甲 M0 infra），先传拿 object_key 再发帖。
// 依赖说明：文件服务接口不在「接口与测试速查」清单内（属底座），此处按芋道默认端点
// /api/infra/file/upload 对接，返回 { code, data:{ url, key } }。若后端甲调整路径，仅改此处一处。
//
// 注意：
// 1. 该端点不在 /api/v1 下，需绕开请求层 baseURL，由运行时 API base 反推文件服务主机；
// 2. 走统一请求层（而非裸 axios），以带上 Authorization: Bearer，否则后端一鉴权就 401。
import { request } from '@/api/request'
import { getApiOrigin } from '@/api/base'
import { ApiError } from '@/utils/error'

const FILE_PATH = '/api/infra/file/upload'

export async function uploadImage(file: File): Promise<string> {
  const fd = new FormData()
  fd.append('file', file)

  const payload = await request<{ key?: string; url?: string } | string>({
    url: `${getApiOrigin()}${FILE_PATH}`,
    // 端点不在 /api/v1 下：baseURL 置空，避免被拼成 /api/v1/api/infra/...
    baseURL: '',
    method: 'POST',
    data: fd,
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 30000,
  })

  const ref = typeof payload === 'string' ? payload : payload?.key ?? payload?.url
  if (!ref) throw new ApiError(5001, '图片上传失败')
  return ref
}
