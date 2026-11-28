import { CAT_HEX, catColor } from '../lib/category';

export function CatTag({ cat }: { cat: string | null }) {
  return cat ? <span className={'cat ' + catColor(cat)}>{cat}</span> : null;
}

/** Ícone 5x5 simétrico derivado do id (arte própria, nada copiado do jogo). */
export function PixelIcon({ id, cat }: { id: string; cat: string | null }) {
  let h = 2166136261;
  for (let i = 0; i < id.length; i++) { h ^= id.charCodeAt(i); h = Math.imul(h, 16777619) >>> 0; }
  const cells: JSX.Element[] = [];
  for (let y = 0; y < 5; y++) {
    for (let x = 0; x < 3; x++) {
      h = Math.imul(h ^ (h >>> 15), 2246822519) >>> 0;
      if ((h >>> 7) % 100 < 58) {
        cells.push(<rect key={x + ',' + y} x={x} y={y} width={1} height={1} />);
        if (x < 2) cells.push(<rect key={(4 - x) + ',' + y} x={4 - x} y={y} width={1} height={1} />);
      }
    }
  }
  return (
    <svg className="picon" viewBox="-0.5 -0.5 6 6" aria-hidden="true" fill={CAT_HEX[catColor(cat)]} shapeRendering="crispEdges">{cells}</svg>
  );
}
