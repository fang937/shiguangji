import http from '@/utils/request';

export const releaseApi = {
  /** 上传 .wgt 或 .apk 包文件（180s 超时支持大包上传） */
  uploadPackage(file, onProgress) {
    const form = new FormData();
    form.append('file', file);
    return http.post('/admin/releases/upload', form, {
      timeout: 180000,
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (evt) => {
        if (onProgress && evt.total) {
          onProgress(Math.round((evt.loaded * 100) / evt.total));
        }
      }
    });
  },
  publish(data) {
    return http.post('/admin/releases', data);
  },
  list(params) {
    return http.get('/admin/releases', { params });
  },
  updateStatus(id, status) {
    return http.put(`/admin/releases/${id}/status`, null, {
      params: { status }
    });
  },
  remove(id) {
    return http.delete(`/admin/releases/${id}`);
  }
};
