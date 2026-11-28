import { useState } from 'react';
import { imageUrl } from '../api';
import { PixelIcon } from './PixelIcon';

/** Novidades: versões publicadas dos plugins que o cliente comprou, com as notas escritas no painel admin. */
export function UpdatePluginThumb({ productId, category, imageId }: { productId: string; category: string | null; imageId?: number | null }) {
  const [failed, setFailed] = useState(false);

  if (imageId === undefined || imageId === null || failed) {
    return <PixelIcon id={productId} cat={category} />;
  }

  return (
    <img
      src={imageUrl(productId, imageId)}
      alt=""
      loading="lazy"
      decoding="async"
      onError={() => setFailed(true)}
    />
  );
}

export function ServerPluginThumb({ productId, category, images }: { productId: string; category: string | null; images: number[] }) {
  const [failed, setFailed] = useState(false);
  if (images.length === 0 || failed) return <PixelIcon id={productId} cat={category} />;
  return <img src={imageUrl(productId, images[0])} alt="" loading="lazy" decoding="async" onError={() => setFailed(true)} />;
}
