<!-- Svelte 4.2.11 -->

<script lang="ts">
  import Icon from "@iconify/svelte";
  import { tick } from "svelte";
  import { t } from "../../../libs/i18n";
  import type { DDS } from "../../../libs/userbox/dds";

  type PickerItem = {
    id: number;
    name: string;
    group?: string;
    badgeLabel?: string;
    badgeClass?: string;
    ddsKey?: string;
  };

  export let label: string;
  export let items: PickerItem[] = [];
  export let selectedId: number;
  export let disabled: boolean = false;
  export let favoriteIds: Set<number> | null = null;
  export let favoriteLimit: number = 0;
  export let favoriteBusy: boolean = false;
  export let pageSize: number = 50;
  export let layout: "list" | "grid-wide" | "grid-square" = "list";
  export let ddsReader: DDS | undefined = undefined;
  export let filterOptions: { value: string; label: string }[] = [];
  export let onSelect: (id: number) => void;
  export let onToggleFavorite: ((id: number, isAdd: boolean) => void) | null = null;

  const listId = `picker-${Math.random().toString(36).slice(2, 9)}`;

  let open = false;
  let search = "";
  let selectedGroup = "";
  let favoritesOnly = false;
  let page = 1;
  let pendingFocus = false;
  let toggleBtn: HTMLButtonElement | undefined;
  let listContainer: HTMLDivElement | undefined;

  function buildPageNumbers(cur: number, total: number): (number | "...")[] {
    if (total <= 7) return Array.from({ length: total }, (_, i) => i + 1);
    const res: (number | "...")[] = [1];
    const start = Math.max(2, cur - 1);
    const end = Math.min(total - 1, cur + 1);
    if (start > 2) res.push("...");
    for (let p = start; p <= end; p++) res.push(p);
    if (end < total - 1) res.push("...");
    res.push(total);
    return res;
  }

  $: selectedItem = items.find((item) => item.id === selectedId);
  $: selectedName = selectedItem?.name ?? t("userbox.picker.unknown", { id: selectedId });
  $: normalizedQuery = open ? search.trim().toLowerCase() : "";
  $: filtered = !open
    ? []
    : !normalizedQuery && !selectedGroup && !(favoritesOnly && favoriteIds)
      ? items
      : items.filter((item) => {
          if (favoritesOnly && favoriteIds && !favoriteIds.has(item.id)) return false;
          if (selectedGroup && item.group !== selectedGroup) return false;
          if (!normalizedQuery) return true;
          return item.name.toLowerCase().includes(normalizedQuery) || String(item.id).includes(normalizedQuery);
        });
  $: totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  $: currentPage = Math.min(Math.max(1, page), totalPages);
  $: pageStart = filtered.length === 0 ? 0 : (currentPage - 1) * pageSize + 1;
  $: pageEnd = Math.min(filtered.length, currentPage * pageSize);
  $: visibleItems = open ? filtered.slice((currentPage - 1) * pageSize, currentPage * pageSize) : [];
  $: pageNumbers = buildPageNumbers(currentPage, totalPages);
  $: favCount = favoriteIds ? favoriteIds.size : 0;
  $: favAtLimit = favoriteIds !== null && favoriteLimit > 0 && favCount >= favoriteLimit;

  function resetPagination() {
    page = 1;
    if (listContainer) listContainer.scrollTop = 0;
  }

  function goToPage(next: number) {
    page = Math.min(Math.max(1, next), totalPages);
    if (listContainer) listContainer.scrollTop = 0;
  }

  $: if (pendingFocus && !disabled && toggleBtn) {
    toggleBtn.focus();
    pendingFocus = false;
  }

  async function handleSelect(id: number) {
    onSelect(id);
    open = false;
    pendingFocus = true;
    await tick();
    if (!disabled && toggleBtn) {
      toggleBtn.focus();
      pendingFocus = false;
    }
  }
</script>

<div class="picker-field">
  <div class="picker-header">
    <span class="picker-label">{label}</span>
    {#if favoriteIds !== null}
      <span class="fav-badge">
        <Icon icon="material-symbols:star-rounded" />
        {favCount}{#if favoriteLimit > 0}/{favoriteLimit}{/if}
      </span>
    {/if}
  </div>

  <div class="picker-current">
    <div class="current-name" title={selectedName}>
      {#if ddsReader && selectedItem?.ddsKey}
        {#await ddsReader.getFile(selectedItem.ddsKey) then thumbUrl}
          {#if thumbUrl}
            <img
              class="current-thumb"
              class:wide={layout === "grid-wide"}
              src={thumbUrl}
              alt={selectedName}
            />
          {/if}
        {/await}
      {/if}
      {#if favoriteIds?.has(selectedId)}
        <span class="fav-mark"><Icon icon="material-symbols:star-rounded" /></span>
      {/if}
      {#if selectedItem?.badgeLabel}
        <span class={`rarity-badge ${selectedItem.badgeClass ?? ""}`}>{selectedItem.badgeLabel}</span>
      {/if}
      <span class="name-text">{selectedName}</span>
    </div>
    <button
      bind:this={toggleBtn}
      type="button"
      class="toggle-btn"
      aria-expanded={open}
      aria-controls={listId}
      aria-label={`${label}: ${t(open ? "userbox.picker.close" : "userbox.picker.change")}`}
      on:click={() => {
        open = !open;
        if (open) resetPagination();
      }}
      {disabled}
    >
      {t(open ? "userbox.picker.close" : "userbox.picker.change")}
    </button>
  </div>

  {#if open}
    <div id={listId} class="picker-panel">
      <div class="picker-controls">
        <input
          type="text"
          bind:value={search}
          on:input={resetPagination}
          placeholder={t("userbox.picker.search")}
          aria-label={`${label} ${t("userbox.picker.search")}`}
        />
        {#if filterOptions.length > 0}
          <select
            class="group-filter"
            bind:value={selectedGroup}
            on:change={resetPagination}
            aria-label={`${label} ${t("userbox.picker.filterAll")}`}
          >
            <option value="">{t("userbox.picker.filterAll")}</option>
            {#each filterOptions as opt (opt.value)}
              <option value={opt.value}>{opt.label}</option>
            {/each}
          </select>
        {/if}
        {#if favoriteIds !== null}
          <button
            type="button"
            class="filter-btn"
            class:active={favoritesOnly}
            aria-pressed={favoritesOnly}
            on:click={() => {
              favoritesOnly = !favoritesOnly;
              resetPagination();
            }}
          >
            <Icon icon="material-symbols:star-rounded" />
            {t("userbox.picker.favoritesOnly")} ({favCount}{#if favoriteLimit > 0}/{favoriteLimit}{/if})
          </button>
        {/if}
      </div>

      {#if visibleItems.length === 0}
        <div class="picker-empty">{t("userbox.picker.empty")}</div>
      {:else}
        {#if layout !== "list" && ddsReader}
          <div
            bind:this={listContainer}
            class="picker-grid"
            class:grid-wide={layout === "grid-wide"}
            class:grid-square={layout === "grid-square"}
          >
            {#each visibleItems as item (item.id)}
              {@const isFav = favoriteIds?.has(item.id) ?? false}
              {@const isSelected = item.id === selectedId}
              {@const favDisabled = disabled || favoriteBusy || (!isFav && favAtLimit)}
              <div class="picker-card" class:selected={isSelected}>
                <button
                  type="button"
                  class="card-select-btn"
                  aria-current={isSelected ? "true" : undefined}
                  on:click={() => handleSelect(item.id)}
                  {disabled}
                >
                  <div class="card-thumb">
                    {#if item.ddsKey}
                      {#await ddsReader.getFile(item.ddsKey) then imgUrl}
                        {#if imgUrl}
                          <img src={imgUrl} alt={item.name} loading="lazy" />
                        {:else}
                          <span class="no-image">{t("userbox.picker.noImage")}</span>
                        {/if}
                      {/await}
                    {:else}
                      <span class="no-image">{t("userbox.picker.noImage")}</span>
                    {/if}
                  </div>
                  <span class="card-name" title={item.name}>{item.name}</span>
                </button>
                <div class="card-footer">
                  {#if item.id >= 0}
                    <span class="item-id">#{item.id}</span>
                  {/if}
                  {#if favoriteIds !== null && onToggleFavorite && item.id >= 0}
                    <button
                      type="button"
                      class="fav-btn"
                      class:active={isFav}
                      disabled={favDisabled}
                      title={!isFav && favAtLimit
                        ? t("userbox.picker.favoriteLimit", { limit: favoriteLimit })
                        : t(isFav ? "userbox.picker.favoriteRemove" : "userbox.picker.favoriteAdd")}
                      aria-label={!isFav && favAtLimit
                        ? t("userbox.picker.favoriteLimit", { limit: favoriteLimit })
                        : t(isFav ? "userbox.picker.favoriteRemove" : "userbox.picker.favoriteAdd")}
                      on:click={() => onToggleFavorite?.(item.id, !isFav)}
                    >
                      <Icon icon={isFav ? "material-symbols:star-rounded" : "material-symbols:star-outline-rounded"} />
                    </button>
                  {/if}
                </div>
              </div>
            {/each}
          </div>
        {:else}
          <div bind:this={listContainer} class="picker-list">
            {#each visibleItems as item (item.id)}
              {@const isFav = favoriteIds?.has(item.id) ?? false}
              {@const isSelected = item.id === selectedId}
              {@const favDisabled = disabled || favoriteBusy || (!isFav && favAtLimit)}
              <div class={`picker-row ${item.badgeClass ?? ""}`} class:selected={isSelected}>
                <button
                  type="button"
                  class="item-btn"
                  aria-current={isSelected ? "true" : undefined}
                  on:click={() => handleSelect(item.id)}
                  {disabled}
                >
                  <span class="item-name">{item.name}</span>
                  {#if item.id >= 0}
                    <span class="item-id">#{item.id}</span>
                  {/if}
                </button>
                {#if favoriteIds !== null && onToggleFavorite && item.id >= 0}
                  <button
                    type="button"
                    class="fav-btn"
                    class:active={isFav}
                    disabled={favDisabled}
                    title={!isFav && favAtLimit
                      ? t("userbox.picker.favoriteLimit", { limit: favoriteLimit })
                      : t(isFav ? "userbox.picker.favoriteRemove" : "userbox.picker.favoriteAdd")}
                    aria-label={!isFav && favAtLimit
                      ? t("userbox.picker.favoriteLimit", { limit: favoriteLimit })
                      : t(isFav ? "userbox.picker.favoriteRemove" : "userbox.picker.favoriteAdd")}
                    on:click={() => onToggleFavorite?.(item.id, !isFav)}
                  >
                    <Icon icon={isFav ? "material-symbols:star-rounded" : "material-symbols:star-outline-rounded"} />
                  </button>
                {/if}
              </div>
            {/each}
          </div>
        {/if}

        <div class="picker-pagination">
          <span class="page-range">
            {t("userbox.picker.range", { start: pageStart, end: pageEnd, total: filtered.length })}
          </span>
          {#if totalPages > 1}
            <div class="page-buttons">
              <button
                type="button"
                class="page-btn"
                disabled={currentPage <= 1}
                aria-label={t("userbox.picker.first")}
                title={t("userbox.picker.first")}
                on:click={() => goToPage(1)}
              >«</button>
              <button
                type="button"
                class="page-btn"
                disabled={currentPage <= 1}
                aria-label={t("userbox.picker.prev")}
                title={t("userbox.picker.prev")}
                on:click={() => goToPage(currentPage - 1)}
              >‹</button>
              {#each pageNumbers as p, idx (typeof p === "number" ? p : `ellipsis-${idx}`)}
                {#if p === "..."}
                  <span class="page-ellipsis">…</span>
                {:else}
                  <button
                    type="button"
                    class="page-btn"
                    class:active={p === currentPage}
                    aria-current={p === currentPage ? "page" : undefined}
                    on:click={() => goToPage(p)}
                  >{p}</button>
                {/if}
              {/each}
              <button
                type="button"
                class="page-btn"
                disabled={currentPage >= totalPages}
                aria-label={t("userbox.picker.next")}
                title={t("userbox.picker.next")}
                on:click={() => goToPage(currentPage + 1)}
              >›</button>
              <button
                type="button"
                class="page-btn"
                disabled={currentPage >= totalPages}
                aria-label={t("userbox.picker.last")}
                title={t("userbox.picker.last")}
                on:click={() => goToPage(totalPages)}
              >»</button>
            </div>
          {/if}
        </div>
      {/if}
    </div>
  {/if}
</div>

<style lang="sass">
@use "../../../vars"

.picker-field
  display: flex
  flex-direction: column
  width: 100%

.picker-header
  display: flex
  align-items: center
  gap: 8px

.picker-label
  font-weight: 500

.fav-badge
  display: inline-flex
  align-items: center
  gap: 2px
  font-size: 0.85em
  color: vars.$c-warning
  opacity: 0.9

.picker-current
  display: flex
  align-items: center
  gap: 1rem
  margin-top: 0.5rem

.current-name
  flex: 1
  min-width: 0
  display: flex
  align-items: center
  gap: 8px
  padding: 0.55em 0.9em
  border-radius: 8px
  background: vars.$ov-light
  border: 1px solid vars.$ov-lighter

  .current-thumb
    width: 36px
    height: 36px
    object-fit: contain
    border-radius: 4px
    flex-shrink: 0

    &.wide
      width: 90px
      height: auto
      aspect-ratio: 576 / 228

  .name-text
    overflow: hidden
    text-overflow: ellipsis
    white-space: nowrap

  .fav-mark
    display: inline-flex
    color: vars.$c-warning
    flex-shrink: 0

.toggle-btn
  flex-shrink: 0

.picker-panel
  margin-top: 0.5rem
  padding: 10px
  border-radius: vars.$border-radius
  background: vars.$c-bg
  border: 1px solid vars.$ov-lighter
  display: flex
  flex-direction: column
  gap: 8px

.picker-controls
  display: flex
  flex-wrap: wrap
  gap: 8px
  align-items: center

  input
    flex: 1 1 180px
    min-width: 0

  .group-filter
    flex-shrink: 0
    max-width: 180px

.filter-btn
  display: inline-flex
  align-items: center
  gap: 4px
  flex-shrink: 0
  background: vars.$ov-light
  border: 1px solid vars.$ov-lighter

  &.active
    border-color: vars.$c-warning
    color: vars.$c-warning

.picker-list
  max-height: 280px
  overflow-y: auto
  display: flex
  flex-direction: column
  gap: 4px

.picker-row
  display: flex
  align-items: center
  gap: 6px
  border-radius: 8px
  background: vars.$ov-light

  &.selected
    outline: 1px solid vars.$c-main
    background: vars.$ov-lighter

  &:global(.rarity-normal)
    border-left: 3px solid #cfd6e0
  &:global(.rarity-bronze)
    border-left: 3px solid #d98c53
  &:global(.rarity-silver)
    border-left: 3px solid #b9c9db
  &:global(.rarity-gold)
    border-left: 3px solid #f4c84b
  &:global(.rarity-platinum)
    border-left: 3px solid #9de8ff
  &:global(.rarity-rainbow)
    border-left: 3px solid #ff8ad4
  &:global(.rarity-special)
    border-left: 3px solid #d29eff

.item-btn
  flex: 1
  min-width: 0
  display: flex
  justify-content: space-between
  align-items: center
  gap: 8px
  text-align: left
  background: transparent
  padding: 0.45em 0.7em

  .item-name
    overflow: hidden
    text-overflow: ellipsis
    white-space: nowrap

.item-id
  opacity: 0.55
  font-size: 0.85em
  flex-shrink: 0

.rarity-badge
  flex-shrink: 0
  font-size: 0.72em
  font-weight: 700
  padding: 0.15em 0.5em
  border-radius: 999px
  border: 1px solid vars.$ov-lighter
  line-height: 1.2

  &:global(.rarity-normal)
    color: #cfd6e0
    border-color: rgba(207, 214, 224, 0.45)
  &:global(.rarity-bronze)
    color: #d98c53
    border-color: rgba(217, 140, 83, 0.55)
  &:global(.rarity-silver)
    color: #b9c9db
    border-color: rgba(185, 201, 219, 0.55)
  &:global(.rarity-gold)
    color: #f4c84b
    border-color: rgba(244, 200, 75, 0.6)
  &:global(.rarity-platinum)
    color: #9de8ff
    border-color: rgba(157, 232, 255, 0.6)
  &:global(.rarity-rainbow)
    color: #1a1a1a
    border-color: transparent
    background: linear-gradient(90deg, #ff9a9e, #fad0c4, #fbc2eb, #a1c4fd, #c2e9fb)
  &:global(.rarity-special)
    color: #d29eff
    border-color: rgba(210, 158, 255, 0.55)

.picker-grid
  display: grid
  gap: 8px
  max-height: 400px
  overflow-y: auto
  align-content: start
  grid-auto-rows: max-content

  &.grid-wide
    grid-template-columns: repeat(auto-fill, minmax(220px, 1fr))

    .card-thumb
      aspect-ratio: 576 / 228
      min-height: 84px

  &.grid-square
    grid-template-columns: repeat(auto-fill, minmax(128px, 1fr))

    .card-thumb
      aspect-ratio: 1
      min-height: 116px

.picker-card
  display: flex
  flex-direction: column
  border-radius: 8px
  background: vars.$ov-light
  border: 1px solid vars.$ov-lighter
  min-height: max-content
  min-width: 0

  &.selected
    border-color: vars.$c-main
    background: vars.$ov-lighter

.card-select-btn
  display: flex
  flex-direction: column
  flex: 0 0 auto
  gap: 6px
  padding: 6px 6px 4px
  background: transparent
  border: none
  text-align: left
  width: 100%
  min-width: 0

.card-thumb
  width: 100%
  flex-shrink: 0
  display: flex
  align-items: center
  justify-content: center
  background: vars.$ov-darker
  border-radius: 6px
  overflow: hidden

  img
    width: 100%
    height: 100%
    object-fit: contain

  .no-image
    font-size: 0.78em
    opacity: 0.5
    user-select: none

.card-name
  width: 100%
  font-size: 0.85em
  overflow: hidden
  text-overflow: ellipsis
  white-space: nowrap

.card-footer
  display: flex
  align-items: center
  justify-content: space-between
  padding: 0 6px 4px

.fav-btn
  flex-shrink: 0
  padding: 0.4em 0.55em
  background: transparent
  display: inline-flex
  align-items: center
  justify-content: center
  font-size: 1.15em
  opacity: 0.7

  &.active
    color: vars.$c-warning
    opacity: 1

  &:disabled
    opacity: 0.3
    cursor: not-allowed

.picker-empty
  padding: 12px
  text-align: center
  opacity: 0.6

.picker-pagination
  display: flex
  flex-wrap: wrap
  align-items: center
  justify-content: space-between
  gap: 8px
  padding-top: 4px

.page-range
  font-size: 0.85em
  opacity: 0.7

.page-buttons
  display: flex
  flex-wrap: wrap
  align-items: center
  gap: 4px

.page-btn
  padding: 0.25em 0.6em
  font-size: 0.85em
  background: vars.$ov-light
  border: 1px solid vars.$ov-lighter

  &.active
    border-color: vars.$c-main
    color: vars.$c-main

  &:disabled
    opacity: 0.35
    cursor: not-allowed

.page-ellipsis
  padding: 0 4px
  opacity: 0.6
</style>
