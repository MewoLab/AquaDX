<!-- Svelte 4.2.11 -->

<script lang="ts">
  import {
    type AquaNetUser,
    type GameUserOption,
    type UserBox,
    type UserCharacter,
    type UserFavorite,
    type UserItem,
  } from "../../libs/generalTypes";
  import { DATA, USER, USERBOX, GAME, SETTING } from "../../libs/sdk";
  import { t, ts } from "../../libs/i18n";
  import { FADE_IN, FADE_OUT, USERBOX_DEFAULT_URL } from "../../libs/config";
  import { fade } from "svelte/transition";
  import StatusOverlays from "../StatusOverlays.svelte";
  import Icon from "@iconify/svelte";
  import GameSettingFields from "./GameSettingFields.svelte";

  import { userboxFileProcess, ddsDB, initializeDb } from "../../libs/userbox/userbox"

  import ChuniItemPicker from "./userbox/ChuniItemPicker.svelte";
  import ChuniPenguinComponent from "./userbox/ChuniPenguin.svelte"
  import ChuniUserplateComponent from "./userbox/ChuniUserplate.svelte";

  import useLocalStorage from "../../libs/hooks/useLocalStorage.svelte";
  import { DDS } from "../../libs/userbox/dds";
  import ChuniMatchingSettings from "./ChuniMatchingSettings.svelte";
  import InputField from "../ui/InputField.svelte";
  import UserOptionSlider from "./UserOptionSlider.svelte";

  let user: AquaNetUser
  let [loading, error, submitting, preview] = [true, "", "", ""]
  let inlineError = ""

  let userOptions: GameUserOption = {};
  let userIsUsingPreset = false;

  type NumericUserBoxField = Exclude<keyof UserBox, "userName">
  // Available (unlocked) options for each kind of item
  // In allItems: 'namePlate', 'frame', 'trophy', 'mapIcon', 'systemVoice', 'avatarAccessory'
  let allItems: Record<string, Record<string, { name?: string | number; style?: number }>> = {}
  let iKinds = { namePlate: 1, frame: 2, trophy: 3, trophySub1: 4, trophySub2: 5, mapIcon: 8, systemVoice: 9, avatarAccessory: 11, stage: 13 }
  const favCollectionKinds: Record<string, number> = { namePlate: 1, trophy: 3, mapIcon: 8, systemVoice: 9, stage: 13 }
  const TROPHY_TIERS = ["normal", "bronze", "silver", "gold", "platinum", "rainbow", "special"] as const
  type TrophyTier = (typeof TROPHY_TIERS)[number]
  const trophyFilterOptions = TROPHY_TIERS.map((tier) => ({ value: tier, label: t(`userbox.trophyRarity.${tier}`) }))

  function resolveItemName(entry: { name?: string | number } | undefined, fallback: string): string {
    const raw = entry?.name
    if (raw === undefined || raw === null) return fallback
    const s = String(raw)
    return s === "" ? fallback : s
  }

  function getTrophyTier(style: unknown): TrophyTier {
    switch (style) {
      case 0: return "normal"
      case 1: return "bronze"
      case 2: return "silver"
      case 3:
      case 4: return "gold"
      case 5:
      case 6: return "platinum"
      case 7:
      case 8: return "rainbow"
      default: return "special"
    }
  }
  // In userbox: 'nameplateId', 'frameId', 'trophyId', 'mapIconId', 'voiceId', 'avatar{Wear/Head/Face/Skin/Item/Front/Back}'
  let userbox: UserBox
  let avatarKinds = ['Wear', 'Head', 'Face', 'Skin', 'Item', 'Front', 'Back'] as const
  // iKey should match allItems keys, and ubKey should match userbox keys
  let userItems: { iKey: string, ubKey: NumericUserBoxField, items: UserItem[], favItemKind: number | null }[] = []
  let characters: UserCharacter[] = []
  let favorites: UserFavorite[] = []
  let favoritesLoaded = false
  let busyFavoriteKey: string | null = null
  const emptyFavSet = new Set<number>()
  let userNameField: any

  $: favMap = favorites.reduce((acc, f) => {
    const key = `${f.favType}:${f.itemKind}`
    let set = acc.get(key)
    if (!set) {
      set = new Set<number>()
      acc.set(key, set)
    }
    set.add(f.itemId)
    return acc
  }, new Map<string, Set<number>>())

  function selectUserboxItem(field: NumericUserBoxField, value: number) {
    if (submitting) return
    const prev = userbox[field]
    inlineError = ""
    userbox[field] = value
    submit(field, prev)
  }

  async function toggleFavorite(favType: number, itemKind: number, itemId: number, isAdd: boolean) {
    const key = `${favType}:${itemKind}:${itemId}`
    if (busyFavoriteKey) return
    inlineError = ""
    busyFavoriteKey = key
    try {
      await USERBOX.setFavorite({ favType, itemKind, itemId, isAdd })
      if (isAdd) {
        if (!favorites.some((f) => f.favType === favType && f.itemKind === itemKind && f.itemId === itemId)) {
          favorites = [...favorites, { favType, itemKind, itemId }]
        }
      } else {
        favorites = favorites.filter((f) => !(f.favType === favType && f.itemKind === itemKind && f.itemId === itemId))
      }
    } catch (e: any) {
      inlineError = e.message
    } finally {
      busyFavoriteKey = null
    }
  }

  // Submit changes
  function submit(field: NumericUserBoxField, prevValue?: number) {
    let obj = { field, value: userbox[field] }
    if (submitting) return
    submitting = obj.field

    USERBOX.setUserBox(obj)
      .catch(e => {
        if (prevValue !== undefined) userbox[field] = prevValue
        inlineError = e.message
      })
      .finally(() => submitting = "")
  }

  // Fetch data from the server
  async function fetchData() {
    const profile = await USERBOX.getProfile().catch(_ => {
      loading = false
      error = t("userbox.error.nodata")
    })
    if (!profile) return
    userbox = profile.user
    userNameField = {key: "gameUsername", value: userbox.userName, type: "String"}
    userItems = Object.entries(iKinds).flatMap(([iKey, iKind]): { iKey: string, ubKey: NumericUserBoxField, items: UserItem[], favItemKind: number | null }[] => {
      if (iKey != 'avatarAccessory') {
        let ubKey = `${iKey}Id`
        if (iKey.slice('trophy'.length, 'trophy'.length + 3) == "Sub") {
          ubKey = `trophyIdSub${iKey.slice('trophySub'.length, 'trophySub'.length + 1)}`;
          iKey = `trophy`;
        }
        if (ubKey == 'namePlateId') ubKey = 'nameplateId'
        if (ubKey == 'systemVoiceId') ubKey = 'voiceId'
        return [{ iKey, ubKey: ubKey as NumericUserBoxField,
          items: profile.items.filter(x => x.itemKind === (iKey === "trophy" ? 3 : iKind)),
          favItemKind: favCollectionKinds[iKey] ?? null
        }]
      }

      return avatarKinds.map((aKind, i) => {
        let items = profile.items.filter(x => x.itemKind === iKind && Math.floor(x.itemId / 100000) % 10 === i + 1)
        return { iKey, ubKey: `avatar${aKind}` as NumericUserBoxField, items, favItemKind: null }
      })
    })

    const [charRes, favRes] = await Promise.allSettled([
      USERBOX.getCharacters(),
      USERBOX.getFavorites(),
    ])
    characters = charRes.status === "fulfilled" ? charRes.value : []
    favoritesLoaded = favRes.status === "fulfilled"
    favorites = favRes.status === "fulfilled" ? favRes.value : []
    if (charRes.status === "rejected" || favRes.status === "rejected") {
      inlineError = t("userbox.picker.favoriteError")
    }

    allItems = await DATA.allItems('chu3').catch(_ => {
      loading = false
      error = t("userbox.error.nodata")
    }) as typeof allItems

    console.log("User Items", userItems)
    console.log("All items", allItems)
    console.log("Userbox", userbox)

    userOptions = await SETTING.optionGet('chu3').catch(_ => {
      loading = false
      error = t("userbox.error.nodata")
    }) as GameUserOption
    if (userOptions["optionSet"] != 3)
      userIsUsingPreset = true;
    
    loading = false
  }

  USER.me().then(u => {
    if (!u) throw new Error(t("userbox.error.nodata"))
    user = u
    return fetchData()
  }).catch((e) => { loading = false; error = e.message });

  function exportData() {
    submitting = "export"
    GAME.export('chu3')
      .then(data => download(JSON.stringify(data), `AquaDX_chu3_export_${userbox.userName}.json`))
      .catch(e => error = e.message)
      .finally(() => submitting = "")
  }

  async function exportBatchManual() {
    submitting = "batchExport"

    const DIFFICULTY_MAP: Record<number, string> = {
      0: "BASIC",
      1: "ADVANCED",
      2: "EXPERT",
      3: "MASTER",
      4: "ULTIMA"
    } as const // WORLD'S END scores not supported by Tachi
    const DAN_MAP: Record<number, string> = {
      1: "DAN_I",
      2: "DAN_II",
      3: "DAN_III",
      4: "DAN_IV",
      5: "DAN_V",
      6: "DAN_INFINITE"
    } as const
    const SKILL_IDS: Record<number, string> = {
      100009: 'CATASTROPHY',
      102009: 'CATASTROPHY',
      103007: 'CATASTROPHY',

      100008: 'ABSOLUTE',
      101008: 'ABSOLUTE',
      102008: 'ABSOLUTE',
      103006: 'ABSOLUTE',

      100007: 'BRAVE',
      101007: 'BRAVE',
      102007: 'BRAVE',
      103005: 'BRAVE',

      100005: 'HARD',
      100006: 'HARD',
      101004: 'HARD',
      101005: 'HARD',
      101006: 'HARD',
      102004: 'HARD',
      102005: 'HARD',
      102006: 'HARD',
      103002: 'HARD',
      103003: 'HARD',
      103004: 'HARD'
    } as const
    // Shamelessly stolen from https://github.com/beer-psi/saekawa/commit/b3bee13e126df2f4e2a449bdf971debb8c95ba40, needs to be updated every major version :(

    let data: any
    let output: any = {
      "meta": {
        "game": "chunithm",
        "playtype": "Single",
        "service": "AquaDX-Manual"
      },
      "scores": [],
      "classes": {}
    }

    try {
      data = await GAME.export('chu3')
    }
    catch (e: any) {
      error = e.message
      submitting = ""
      return
    }

    if (data && "userPlaylogList" in data) {
      for (let score of data.userPlaylogList) {
        let clearLamp = null
        let noteLamp = null

        if (score.level in DIFFICULTY_MAP) {
          if (score.isClear) {
            clearLamp = score.skillId in SKILL_IDS ? SKILL_IDS[score.skillId] : "CLEAR"
          }
          else {
            clearLamp = "FAILED"
          }

          if (score.score === 1010000) {
            noteLamp = "ALL JUSTICE CRITICAL"
          }
          else if (score.isAllJustice) {
            noteLamp = "ALL JUSTICE"
          }
          else if (score.isFullCombo) {
            noteLamp = "FULL COMBO"
          }
          else {
            noteLamp = "NONE"
          }

          output.scores.push({
            "score": score.score,
            "clearLamp": clearLamp,
            "noteLamp": noteLamp,
            "judgements": {
              "jcrit": score.judgeHeaven + score.judgeCritical,
              "justice": score.judgeJustice,
              "attack": score.judgeAttack,
              "miss": score.judgeGuilty
            },
            "matchType": "inGameID",
            "identifier": score.musicId.toString(),
            "difficulty": DIFFICULTY_MAP[score.level],
            "timeAchieved": score.sortNumber * 1000,
            "optional": {
              "maxCombo": score.maxCombo
            }
          })
        }
      }
    }

    if (data.userData.classEmblemMedal in DAN_MAP) {
      output.classes["dan"] = DAN_MAP[data.userData.classEmblemMedal]
    }

    if (data.userData.classEmblemBase in DAN_MAP) {
      output.classes["emblem"] = DAN_MAP[data.userData.classEmblemBase]
    }

    download(JSON.stringify(output), `AquaDX_chu3_BatchManualExport_${userbox.userName}.json`)
    submitting = ""
  }

  function download(data: string, filename: string) {
    const blob = new Blob([data]);
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
  }

  let DDSreader: DDS | undefined;

  let USERBOX_PROGRESS = 0;
  let USERBOX_SETUP_RUN = false;
  let USERBOX_SETUP_MODE = false;
  let USERBOX_SETUP_TEXT = t("userbox.new.setup");

  let USERBOX_ENABLED = useLocalStorage("userboxNew", false);
  let USERBOX_PROFILE_ENABLED = useLocalStorage("userboxNewProfile", false);
  let USERBOX_INSTALLED = false;
  let USERBOX_SUPPORT = "webkitGetAsEntry" in DataTransferItem.prototype;

  type AvatarField = `avatar${(typeof avatarKinds)[number]}`;
  let userboxSelected: AvatarField = "avatarWear";
  const userboxNewOptions = ["namePlate", "systemVoice", "frame", "trophy", "mapIcon", "stage"]

  async function userboxSafeDrop(event: Event & { currentTarget: EventTarget & HTMLInputElement; }) {
    if (!event.target) return null;
    let input = event.target as HTMLInputElement;
    let folder = input.webkitEntries[0];
    error = await userboxFileProcess(folder, (progress: number, progressString: string) => {
      USERBOX_SETUP_TEXT = progressString;
      USERBOX_PROGRESS = progress;
    }) ?? "";
  }

  let USERBOX_URL_STATE = useLocalStorage("userboxURL", USERBOX_DEFAULT_URL);
  function userboxHandleInput(baseURL: string, isSetByServer: boolean = false) {
    if (baseURL != "")
      try {
        // validate url
        new URL(baseURL, location.href);
      } catch(err) {
        if (isSetByServer)
          return;
        return error = t("userbox.new.error.invalidUrl")
      }
    USERBOX_URL_STATE.value = baseURL;
    USERBOX_ENABLED.value = true;
    USERBOX_PROFILE_ENABLED.value = true;
    location.reload();
  }

  if (USERBOX_DEFAULT_URL && !USERBOX_URL_STATE.value)
    userboxHandleInput(USERBOX_DEFAULT_URL, true);

  indexedDB.databases().then(async (dbi) => {
    let databaseExists = dbi.some(db => db.name == "userboxChusanDDS");
    if (USERBOX_URL_STATE.value && databaseExists) {
      indexedDB.deleteDatabase("userboxChusanDDS")
    }
    if (databaseExists) {
      await initializeDb();
    }
    if (databaseExists || USERBOX_URL_STATE.value) {
      DDSreader = new DDS(ddsDB);
      USERBOX_INSTALLED = databaseExists || USERBOX_URL_STATE.value != "";
    }
  })

</script>

<StatusOverlays {error} loading={loading || !!submitting} />
{#if !loading && !error}
<div>
  <div class="general-options">
    <GameSettingFields game="chu3"/>

    <InputField bind:field={userNameField}
      callback={() => USERBOX.setUserBox({ field: "userName", value: userNameField.value })}/>

    <!-- User Options -->
    {#if userIsUsingPreset}
      <blockquote class="info">
        {t('settings.options.all.preset-warning')}
      </blockquote>
    {/if}
    <div class="fields-ranges">
      <UserOptionSlider 
        game="chu3" type="headphone" 
        minValue={0} maxValue={60} 
        defaultValue={userOptions["headphone"]} 
        getTextFunction={(value: number) => `${((value / 60) * 100).toFixed(0)}%`} 
       />
      <UserOptionSlider 
        game="chu3" type="trackSkip" 
        minValue={0} maxValue={7} 
        defaultValue={userOptions["trackSkip"]} 
        getTextFunction={(value: number) => [t('settings.options.all.none'), `S`, `S+`, `SS`, `SS+`, `SSS`, `SSS+`, t('settings.options.all.personal-best')][value]} 
      />
      <UserOptionSlider 
        game="chu3" type="speed" 
        minValue={0} maxValue={61} 
        defaultValue={userOptions["speed"]} 
        getTextFunction={(value: number) => value >= 61 ? "SONIC" : value < 55 ? `${(value / 4) + 1}` : `${value - 40}`} 
      />
      <UserOptionSlider 
        game="chu3" type="speed_120" 
        minValue={0} maxValue={61} 
        defaultValue={userOptions["speed_120"]} 
        getTextFunction={(value: number) => value >= 61 ? "SONIC" : value < 55 ? `${(value / 4) + 1}` : `${value - 40}`} 
      />
    </div>
  </div>
  <h2>{t("userbox.header.userbox")}</h2>
  {#if inlineError}
    <blockquote class="inline-error">
      <span>{inlineError}</span>
      <button type="button" on:click={() => (inlineError = "")}>{t("userbox.picker.close")}</button>
    </blockquote>
  {/if}
  {#if USERBOX_ENABLED.value && USERBOX_INSTALLED}
    {@const activeTrophyName = resolveItemName(allItems.trophy?.[userbox.trophyId], t("userbox.picker.unknown", { id: userbox.trophyId }))}
    <div class="chuni-userbox-container">
      <ChuniUserplateComponent chuniCharacter={userbox.characterId} chuniLevel={userbox.level.toString()} chuniRating={userbox.playerRating / 100}
        chuniNameplate={userbox.nameplateId} chuniName={userbox.userName} chuniTrophyName={activeTrophyName}></ChuniUserplateComponent>
      <ChuniPenguinComponent chuniWear={userbox.avatarWear} chuniHead={userbox.avatarHead} chuniBack={userbox.avatarBack}
        chuniFront={userbox.avatarFront} chuniFace={userbox.avatarFace} chuniItem={userbox.avatarItem}
        chuniSkin={userbox.avatarSkin}></ChuniPenguinComponent>
    </div>
    <div class="chuni-userbox-row">
      {#each avatarKinds as avatarKind}
        {@const avatarItemId = userbox[`avatar${avatarKind}`]}
        {@const avatarItemName = resolveItemName(allItems.avatarAccessory?.[avatarItemId], t("userbox.picker.unknown", { id: avatarItemId }))}
        {#await DDSreader?.getFile(`avatarAccessoryThumbnail:${avatarItemId.toString().padStart(8, "0")}`) then imageURL}
          <button on:click={() => userboxSelected = `avatar${avatarKind}`}>
            <img src={imageURL} class={userboxSelected == `avatar${avatarKind}` ? "focused" : ""} alt={avatarItemName} title={avatarItemName}>
          </button>
        {/await}
      {/each}
    </div>
    <div class="chuni-userbox">
      {#each userItems.find(f => f.ubKey == userboxSelected)?.items ?? [] as item}
        {@const avatarName = resolveItemName(allItems.avatarAccessory?.[item.itemId], t("userbox.picker.unknown", { id: item.itemId }))}
        {#await DDSreader?.getFile(`avatarAccessoryThumbnail:${item.itemId.toString().padStart(8, "0")}`) then imageURL}
          <button on:click={() => selectUserboxItem(userboxSelected, item.itemId)}>
            <img src={imageURL} alt={avatarName} title={avatarName}>
          </button>
        {/await}
      {/each}
    </div>
  {/if}
  <div class="fields">
    {#if characters.length > 0}
      {@const useAquaBox = USERBOX_ENABLED.value && USERBOX_INSTALLED && !!DDSreader}
      <ChuniItemPicker
        label={ts("userbox.characterId")}
        items={characters.map((c) => ({
          id: c.characterId,
          name: resolveItemName(allItems.chara?.[c.characterId], t("userbox.picker.unknownCharacter", { id: c.characterId })),
          ddsKey: `characterThumbnail:${c.characterId.toString().padStart(6, "0")}`,
        }))}
        selectedId={userbox.characterId}
        disabled={!!submitting}
        layout={useAquaBox ? "grid-square" : "list"}
        pageSize={useAquaBox ? 24 : 50}
        ddsReader={useAquaBox ? DDSreader : undefined}
        favoriteIds={favoritesLoaded ? (favMap.get("0:3") ?? emptyFavSet) : null}
        favoriteLimit={50}
        favoriteBusy={busyFavoriteKey !== null}
        onSelect={(id) => selectUserboxItem("characterId", id)}
        onToggleFavorite={favoritesLoaded ? (id, isAdd) => toggleFavorite(0, 3, id, isAdd) : null}
      />
    {/if}
    {#each (USERBOX_ENABLED.value && USERBOX_INSTALLED ? userItems.filter(i => userboxNewOptions.includes(i.iKey)) : userItems) as { iKey, ubKey, items, favItemKind } (ubKey)}
      {#if items.length > 0}
        {@const useAquaBox = USERBOX_ENABLED.value && USERBOX_INSTALLED && !!DDSreader}
        {@const pickerItems = items.map((option) => {
          const entry = allItems[iKey]?.[option.itemId]
          const name = resolveItemName(entry, t("userbox.picker.unknown", { id: option.itemId }))
          if (iKey === "namePlate") {
            return {
              id: option.itemId,
              name,
              ddsKey: `nameplate:${option.itemId.toString().padStart(8, "0")}`,
            }
          }
          if (iKey === "trophy") {
            const tier = getTrophyTier(entry?.style)
            return {
              id: option.itemId,
              name,
              group: tier,
              badgeLabel: t(`userbox.trophyRarity.${tier}`),
              badgeClass: `rarity-${tier}`,
            }
          }
          return { id: option.itemId, name }
        })}
        {@const finalItems = (ubKey === "trophyIdSub1" || ubKey === "trophyIdSub2") && !pickerItems.some((item) => item.id === -1)
          ? [{ id: -1, name: t("userbox.picker.none") }, ...pickerItems]
          : pickerItems}
        <ChuniItemPicker
          label={ts(`userbox.${ubKey}`)}
          items={finalItems}
          selectedId={userbox[ubKey]}
          disabled={!!submitting}
          layout={iKey === "namePlate" && useAquaBox ? "grid-wide" : "list"}
          pageSize={iKey === "namePlate" && useAquaBox ? 16 : 50}
          ddsReader={iKey === "namePlate" && useAquaBox ? DDSreader : undefined}
          filterOptions={iKey === "trophy" ? trophyFilterOptions : []}
          favoriteIds={favoritesLoaded && favItemKind !== null ? (favMap.get(`1:${favItemKind}`) ?? emptyFavSet) : null}
          favoriteLimit={favoritesLoaded && favItemKind !== null ? 30 : 0}
          favoriteBusy={busyFavoriteKey !== null}
          onSelect={(id) => selectUserboxItem(ubKey, id)}
          onToggleFavorite={favoritesLoaded && favItemKind !== null ? (id, isAdd) => toggleFavorite(1, favItemKind, id, isAdd) : null}
        />
      {/if}
    {/each}
  </div>

  {#if USERBOX_INSTALLED}
    <!-- god this is a mess but idgaf atp -->
    <div class="field boolean" style:margin-top="1em">
      <input type="checkbox" bind:checked={USERBOX_ENABLED.value} id="newUserbox">
      <label for="newUserbox">
        <span class="name">{t("userbox.new.activate")}</span>
        <span class="desc">{t(`userbox.new.activate_desc`)}</span>
      </label>
    </div>
    <div class="field boolean" style:margin-top="1em">
      <input type="checkbox" bind:checked={USERBOX_PROFILE_ENABLED.value} id="newUserboxProfile">
      <label for="newUserboxProfile">
        <span class="name">{t("userbox.new.activate_profile")}</span>
        <span class="desc">{t(`userbox.new.activate_profile_desc`)}</span>
      </label>
    </div>
  {/if}
  {#if USERBOX_SUPPORT && !USERBOX_DEFAULT_URL}
    <p>
      <button on:click={() => USERBOX_SETUP_RUN = !USERBOX_SETUP_RUN}>{t(!USERBOX_INSTALLED ? `userbox.new.activate_first` : `userbox.new.activate_update`)}</button>
    </p>
  {/if}
  <ChuniMatchingSettings/><br>
  <button class="exportButton" on:click={exportData}>
    <Icon icon="bxs:file-export"/>
    {t('settings.export')}
  </button>
  <button class="exportBatchManualButton" on:click={exportBatchManual}>
    <Icon icon="bxs:file-export"/>
    {t('settings.batchManualExport')}
  </button>
</div>
{/if}

{#if USERBOX_SETUP_RUN && !error}
  <div class="overlay" transition:fade>
    <div>
      <h2>{t('userbox.new.name')}</h2>
      <span>{USERBOX_SETUP_MODE ? t('userbox.new.url_warning') : USERBOX_SETUP_TEXT}</span>
      <div class="actions">
        {#if USERBOX_SETUP_MODE}
          <input type="text" on:keyup={e => {if (e.key == "Enter") { userboxHandleInput((e.target as HTMLInputElement).value) }}} class="add-margin" placeholder="Base URL">
        {:else}
          {#if USERBOX_PROGRESS != 0}
            <div class="progress">
              <div class="progress-bar" style="width: {USERBOX_PROGRESS}%"></div>
            </div>
          {:else}
          <p class="notice add-margin">
            {t('userbox.new.setup.notice')}
          </p>
          <button class="drop-btn">
            <input type="file" on:input={userboxSafeDrop} on:click={e => e.preventDefault()}>
            {t('userbox.new.drop')}
          </button>
          {/if}
        {/if}
        {#if USERBOX_PROGRESS == 0}
          <button on:click={() => USERBOX_SETUP_RUN = false}>
            {t('back')}
          </button>
          <button on:click={() => USERBOX_SETUP_MODE = !USERBOX_SETUP_MODE}>
            {t(USERBOX_SETUP_MODE ? 'userbox.new.switch.to_drop' : 'userbox.new.switch.to_url')}
          </button>
        {/if}
      </div>
    </div>
  </div>
{/if}

<style lang="sass">
@use "../../vars"

input
  width: 100%

.general-options
  display: flex
  flex-direction: column
  flex-wrap: wrap
  gap: 12px

p.notice
  opacity: 0.6
  margin-top: 0

.progress
  width: 100%
  height: 10px
  box-shadow: 0 0 1px 1px vars.$ov-lighter
  border-radius: 25px
  margin-bottom: 15px
  overflow: hidden

  .progress-bar
    background: #b3c6ff
    height: 100%
    border-radius: 25px


.add-margin, .drop-btn
  margin-bottom: 1em

.drop-btn
  position: relative
  width: 100%
  aspect-ratio: 3
  background: transparent
  box-shadow: 0 0 1px 1px vars.$ov-lighter

  > input
    position: absolute
    top: 0
    left: 0
    width: 100%
    height: 100%
    opacity: 0


.inline-error
  display: flex
  align-items: center
  justify-content: space-between
  gap: 12px
  margin-bottom: 12px
  color: vars.$c-error

.fields
  display: flex
  flex-direction: column
  gap: 12px
  width: 100%
  flex-grow: 0

.field
  display: flex
  flex-direction: column
  width: 100%

  label
    max-width: max-content


.field.boolean
  display: flex
  flex-direction: row
  align-items: center
  gap: 1rem
  width: auto

  input
    width: auto
    aspect-ratio: 1 / 1

  label
    display: flex
    flex-direction: column
    max-width: max-content

    .desc
      opacity: 0.6


.fields-ranges
  display: flex
  flex-wrap: wrap
  margin: 0.5rem 0
  gap: 0 1rem
  justify-content: center

  :global(.field)
    flex: calc(50% - 1rem)
    width: 50%

/* AquaBox */

.chuni-userbox-row
  width: 100%
  display: flex

  button
    padding: 0
    margin: 0
    width: 100%
    flex: 0 1 100%
    background: none
    aspect-ratio: 1

    img
      width: 100%
      filter: brightness(50%)

      &.focused
        filter: brightness(75%)

.chuni-userbox
  width: calc(100% - 20px)
  height: 350px

  display: flex
  flex-direction: row
  flex-wrap: wrap
  padding: 10px
  background: vars.$c-bg
  border-radius: 16px
  overflow-y: auto
  margin-bottom: 15px
  justify-content: center

  button
    padding: 0
    margin: 0
    width: 20%
    align-self: flex-start
    background: none
    aspect-ratio: 1

    img
      width: 100%

.chuni-userbox-container
  display: flex
  align-items: center
  justify-content: center

@media (max-width: 1000px)
  .chuni-userbox-container
    flex-wrap: wrap
</style>
