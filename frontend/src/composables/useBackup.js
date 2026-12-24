import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { downloadBackup, saveBlob } from '../api/backup'

/* 一键备份：下载后即得 zip（含数据库、配置与证书），走后端权限校验 */
export function useBackup() {
  const backuping = ref(false)

  async function backupNow() {
    backuping.value = true
    try {
      const blob = await downloadBackup()
      const now = new Date()
      const pad = (n) => String(n).padStart(2, '0')
      const stamp = `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}_${pad(now.getHours())}${pad(now.getMinutes())}${pad(now.getSeconds())}`
      saveBlob(blob, `backup_${stamp}.zip`)
      ElMessage.success('备份已开始下载')
    } catch (e) {
      // 拦截器已提示
    } finally {
      backuping.value = false
    }
  }

  return { backuping, backupNow }
}
