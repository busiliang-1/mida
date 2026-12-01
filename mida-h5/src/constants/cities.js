export const CITIES = [
  { code: '', name: '全部城市' },
  { code: '513401', name: '西昌' },
  { code: '510421', name: '米易' },
  { code: '513424', name: '德昌' },
  { code: '513402', name: '会理' },
  { code: '513433', name: '冕宁' },
  { code: '510400', name: '攀枝花' },
  { code: '510100', name: '成都' },
  { code: '510700', name: '绵阳' }
]

export function cityNameOf(code) {
  const matched = CITIES.find((item) => item.code === String(code || ''))
  return matched ? matched.name : '全部城市'
}
