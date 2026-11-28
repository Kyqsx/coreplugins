import { useEffect, useState } from 'react';
import { api } from '../../api';
import type { LibraryItem } from '../../api';
import { msg } from '../../lib/format';

export function useLibraryImages(library: LibraryItem[], ready: boolean) {
  const [catalogImages, setCatalogImages] = useState<Record<string, number[]>>({});
  const [imageErr, setImageErr] = useState('');

  useEffect(() => {
    if (!ready || !library.some(p => !p.images?.length)) return;
    let alive = true;
    api.catalog().then(items => {
      if (!alive) return;
      const images: Record<string, number[]> = {};
      items.forEach(item => { if (item.images.length > 0) images[item.id] = item.images; });
      setCatalogImages(images);
      setImageErr('');
    }).catch(e => { if (alive) setImageErr(msg(e)); });
    return () => { alive = false; };
  }, [library, ready]);

  return { catalogImages, imageErr };
}
