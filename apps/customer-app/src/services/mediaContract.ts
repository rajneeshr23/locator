import { apiRequest } from './apiClient';
import { LocalReferencePhoto, MediaCategory, MediaMetadataResponse } from '../types/api';

export interface MediaUploadUrlRequest {
  category?: MediaCategory;
  destinationId?: string | null;
  entranceId?: string | null;
  handoverPointId?: string | null;
  contentType: 'image/jpeg' | 'image/png' | 'image/webp';
  fileSizeBytes: number;
  description?: string | null;
}

export interface MediaUploadUrlResponse {
  mediaId: string;
  category: MediaCategory;
  uploadUrl: string;
  storageKey: string;
  expiresAt: string;
}

export interface MediaSignedUrlResponse {
  mediaId: string;
  downloadUrl: string;
  thumbnailUrl?: string | null;
  expiresAt: string;
}

export const mediaService = {
  requestUploadUrl(input: MediaUploadUrlRequest): Promise<MediaUploadUrlResponse> {
    return apiRequest<MediaUploadUrlResponse>('/media/upload-url', {
      method: 'POST',
      body: input,
    });
  },

  confirmUpload(mediaId: string): Promise<MediaMetadataResponse> {
    return apiRequest<MediaMetadataResponse>(`/media/${mediaId}/confirm`, {
      method: 'POST',
    });
  },

  getSignedUrl(mediaId: string): Promise<MediaSignedUrlResponse> {
    return apiRequest<MediaSignedUrlResponse>(`/media/${mediaId}/url`);
  },

  getMetadata(mediaId: string): Promise<MediaMetadataResponse> {
    return apiRequest<MediaMetadataResponse>(`/media/${mediaId}`);
  },

  listByDestination(destinationId: string): Promise<MediaMetadataResponse[]> {
    return apiRequest<MediaMetadataResponse[]>(`/media/by-destination/${destinationId}`);
  },

  async uploadReferencePhoto(
    photo: LocalReferencePhoto,
    links: {
      category?: MediaCategory;
      destinationId?: string | null;
      entranceId?: string | null;
      handoverPointId?: string | null;
    },
  ): Promise<MediaMetadataResponse> {
    const localResponse = await fetch(photo.uri);
    if (!localResponse.ok) {
      throw new Error(`Unable to read selected image (${localResponse.status})`);
    }
    const blob = await localResponse.blob();
    const resolvedSize = blob.size > 0 ? blob.size : photo.fileSizeBytes;
    const category =
      links.category ?? photo.category ?? (links.handoverPointId ? 'HANDOVER_POINT' : 'ENTRANCE');

    const uploadTicket = await this.requestUploadUrl({
      category,
      destinationId: links.destinationId ?? null,
      entranceId: links.entranceId ?? null,
      handoverPointId: links.handoverPointId ?? null,
      contentType: photo.mimeType,
      fileSizeBytes: resolvedSize,
      description: photo.caption ?? null,
    });

    const storagePut = await fetch(uploadTicket.uploadUrl, {
      method: 'PUT',
      headers: {
        'Content-Type': photo.mimeType,
      },
      body: blob,
    });

    if (!storagePut.ok) {
      throw new Error(`Object storage upload failed (${storagePut.status})`);
    }

    return this.confirmUpload(uploadTicket.mediaId);
  },
};

export const mediaServiceContract = mediaService;
