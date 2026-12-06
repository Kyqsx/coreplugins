import { useSyncExternalStore } from 'react';

/** Categoria selecionada e lista de categorias do catálogo, compartilhadas entre a home e o menu do celular. */
interface State { categories: string[]; filter: string }

let state: State = { categories: [], filter: '' };
const subs = new Set<() => void>();
const set = (next: State) => { state = next; subs.forEach(f => f()); };

export const categoriesOf = (items: { category: string | null }[]): string[] =>
  Array.from(new Set(items.map(i => i.category).filter((c): c is string => !!c)));

export function setCategories(categories: string[]) {
  if (categories.length === state.categories.length && categories.every((c, i) => c === state.categories[i])) return;
  set({ ...state, categories });
}

export function setCategoryFilter(filter: string) {
  if (filter !== state.filter) set({ ...state, filter });
}

export function useCatalogFilter(): State {
  return useSyncExternalStore(
    cb => { subs.add(cb); return () => { subs.delete(cb); }; },
    () => state,
  );
}
