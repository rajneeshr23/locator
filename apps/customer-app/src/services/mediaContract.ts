import { apiRequest } from './apiClient';

/**
 * Contract matching shared/api-contracts/media-api.yaml for Phase 7 (Media Service).
 * Screen 9 stages local photos cleanly without faking upload responses before media-service is deployed.
 */
export interface MediaUploadUrlRequest {
  destinationId?: string | null;
  entranceId?: string | null;
  handoverPointId?: string | null;
  contentType: 'image/jpeg' | 'image/png' | 'image/webp';
  fileSizeBytes: number;
}

export interface MediaUploadUrlResponse {
  mediaId: string;
  uploadUrl: string;
  storageKey: string;
  expiresAt: string;
}

export const mediaServiceContract = {
  requestUploadUrl(input: MediaUploadUrlRequest): Promise<MediaUploadUrlResponse> {
    return apiRequest<MediaUploadUrlResponse>('/media/upload-url', {
      method: 'POST',
      body: input,
    });
  },

  completeUpload(mediaId: string): Promise<void> {
    return apiRequest<void>(`/media/${mediaId}/complete`, {
      method: 'POST',
    });
  },
};
