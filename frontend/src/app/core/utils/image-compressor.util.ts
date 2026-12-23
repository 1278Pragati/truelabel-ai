export const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const MAX_IMAGE_SIZE_BYTES = 2 * 1024 * 1024; // 2 MB
export const DEFAULT_MAX_SIDE = 1600;

export function isValidImageType(file: File | Blob): boolean {
  return ALLOWED_IMAGE_TYPES.includes(file.type);
}

export function calculateTargetDimensions(
  width: number,
  height: number,
  maxSide = DEFAULT_MAX_SIDE,
): { width: number; height: number } {
  if (width <= 0 || height <= 0) {
    return { width: Math.max(1, width), height: Math.max(1, height) };
  }

  if (width <= maxSide && height <= maxSide) {
    return { width, height };
  }

  const aspectRatio = width / height;

  if (width > height) {
    const targetWidth = maxSide;
    const targetHeight = Math.round(maxSide / aspectRatio);
    return { width: targetWidth, height: Math.max(1, targetHeight) };
  } else {
    const targetHeight = maxSide;
    const targetWidth = Math.round(maxSide * aspectRatio);
    return { width: Math.max(1, targetWidth), height: targetHeight };
  }
}

export async function compressImage(
  file: File | Blob,
  maxSide = DEFAULT_MAX_SIDE,
  maxSizeBytes = MAX_IMAGE_SIZE_BYTES,
): Promise<Blob> {
  // Try using createImageBitmap with EXIF orientation if available in browser
  let imageBitmap: ImageBitmap | null = null;
  let imgElement: HTMLImageElement | null = null;
  let origWidth = 0;
  let origHeight = 0;

  if (typeof createImageBitmap === 'function') {
    try {
      imageBitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
      origWidth = imageBitmap.width;
      origHeight = imageBitmap.height;
    } catch {
      imageBitmap = null;
    }
  }

  if (!imageBitmap) {
    // Fallback using HTMLImageElement
    imgElement = await new Promise<HTMLImageElement>((resolve, reject) => {
      const img = new Image();
      const url = URL.createObjectURL(file);
      img.onload = () => {
        URL.revokeObjectURL(url);
        resolve(img);
      };
      img.onerror = (e) => {
        URL.revokeObjectURL(url);
        reject(new Error(`Failed to load image for compression: ${e}`));
      };
      img.src = url;
    });
    origWidth = imgElement.naturalWidth || imgElement.width;
    origHeight = imgElement.naturalHeight || imgElement.height;
  }

  const { width, height } = calculateTargetDimensions(origWidth, origHeight, maxSide);

  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');

  if (!ctx) {
    if (imageBitmap) imageBitmap.close();
    throw new Error('Canvas 2D context not available');
  }

  if (imageBitmap) {
    ctx.drawImage(imageBitmap, 0, 0, width, height);
    imageBitmap.close();
  } else if (imgElement) {
    ctx.drawImage(imgElement, 0, 0, width, height);
  }

  // Iteratively step down quality if file exceeds maxSizeBytes
  const targetMime = file.type === 'image/png' ? 'image/png' : 'image/jpeg';
  const qualities = [0.92, 0.85, 0.75, 0.65, 0.5];

  for (const quality of qualities) {
    const blob = await new Promise<Blob | null>((resolve) => {
      canvas.toBlob(resolve, targetMime, quality);
    });

    if (blob && (blob.size <= maxSizeBytes || quality === qualities[qualities.length - 1])) {
      return blob;
    }
  }

  // Fallback to initial blob if canvas export somehow produced null
  return file;
}
