import { createContext, useContext, useEffect, useState, type ReactNode } from "react";

const english = {
  appName: "Ca l'espiga",
  language: "Language",
  navOverview: "Overview",
  navEnergy: "Energy",
  navWater: "Water",
  navLoads: "Loads",
  navTemperatures: "Temperatures",
  navigationMenu: "Navigation menu",
  openNavigationMenu: "Open navigation menu",
  pageNavigation: "Page navigation",
  notFoundTitle: "Page not found",
  notFoundDescription: "The page you're looking for doesn't exist or has been moved.",
  pageLoadError: "This page didn't load",
  pageLoadErrorDescription:
    "Something went wrong on our end. You can try refreshing or head back home.",
  tryAgain: "Try again",
  goHome: "Go home",
  homeDescription: "Home automation dashboard for energy, water and loads",
  overviewDescription: "Live overview of energy, temperatures, water and automatic loads.",
  energyDescription: "Detailed energy flow between solar, grid, battery and home.",
  waterDescription: "Water level and stored liters in the tank and pond.",
  loadsDescription: "Status, power and daily energy of every automatically managed load.",
  temperaturesDescription: "Temperature readings and controller status around the house.",
  connectionTitle: "Home data connection: {status}",
  connectionConnecting: "Connecting",
  connectionLive: "Live",
  connectionReconnecting: "Reconnecting",
  connectionOffline: "Offline",
  connectionError: "Connection error",
  connectionMock: "Mock live",
  overviewHint: "Live readings from around the house",
  energyHint: "Select an item to see its history and settings",
  waterHint: "Select a reservoir to see its history and settings",
  loadsHint: "Select a device to see its history and settings",
  temperaturesHint: "Select a reading to see its history; configurable devices also have settings",
  details: "Details →",
  energyFlow: "Energy flow",
  solar: "Solar",
  grid: "Grid",
  battery: "Battery",
  home: "Home",
  exporting: "Exporting",
  consuming: "Consuming",
  noGridFlow: "No grid flow",
  charging: "Charging",
  discharging: "Discharging",
  charged: "Charged",
  discharged: "Discharged",
  discarded: "Discarded",
  today: "Today",
  import: "Import",
  export: "Export",
  from: "from",
  to: "to",
  noFlow: "No flow",
  temperatures: "Temperatures",
  waterStorage: "Water storage",
  automaticLoads: "Automatic loads",
  on: "on",
  off: "off",
  fanOn: "ON",
  fanOff: "OFF",
  close: "Close",
  previousSlide: "Previous slide",
  nextSlide: "Next slide",
  carousel: "carousel",
  slide: "slide",
  pagination: "Pagination",
  goToPreviousPage: "Go to previous page",
  goToNextPage: "Go to next page",
  previous: "Previous",
  next: "Next",
  morePages: "More pages",
  breadcrumb: "Breadcrumb",
  more: "More",
  sidebar: "Sidebar",
  mobileSidebarDescription: "Displays the mobile sidebar.",
  toggleSidebar: "Toggle Sidebar",
  allPumpsIdle: "All pumps idle",
  level: "Level",
  of: "of",
  statusSyncing: "Syncing",
  statusWarning: "Warning",
  statusError: "Error",
  period: "Period",
  period24Hours: "24 h",
  period7Days: "7 days",
  period30Days: "30 days",
  settingsTitle: "{name} settings",
  settingsDescription: "Changes apply to this device's automation.",
  loadingSettings: "Loading settings…",
  settingsLoadFailed: "Could not load these settings.",
  settingsSaveFailed: "Could not save these settings. Please try again.",
  settingsTemporarilyUnavailable:
    "Settings could not be saved right now. Please try again in a few moments.",
  settingsChangedReloaded:
    "Settings changed elsewhere. The latest values are loaded; review and save again.",
  settingsReloadFailed: "Settings changed elsewhere, but the latest values could not be loaded.",
  settingsValidationFailedRange: "The value has to be in the range {min} - {max}",
  batteryFanMode: "Battery fan mode",
  modeAutomatic: "Automatic",
  modeOn: "On",
  modeOff: "Off",
  cancel: "Cancel",
  save: "Save",
  settingsSaved: "{name} settings saved",
  todayEnergy: "Today {value} kWh",
  chartDayHour: "D{day} {hour}h",
  chartDay: "Day {day}",
  stateOn: "on",
  stateOff: "off",
  stateDisabled: "disabled",
  stateHot: "hot",
  stateCold: "cold",
  solarProduction: "Solar production",
  gridPower: "Grid power (+import / −export)",
  batteryStateOfCharge: "Battery state of charge",
  homeConsumption: "Home consumption",
  tankLevel: "Tank level",
  pondLevel: "Pond level",
  carChargerPower: "Car charger power",
  waterHeaterPower: "Water heater power",
  infraredStovePower: "Infrared stove power",
  poolPumpPower: "Pool pump power",
  outdoorTemperature: "Outdoor temperature",
  batteriesClosetTemperature: "Batteries closet temperature",
  electronicsClosetTemperature: "Electronics closet temperature",
  batteryTemperature: "Battery temperature",
  waterHeaterTemperature: "Water heater temperature",
  automaticControl: "Automatic control",
  mode: "Mode",
  minimumSurplusToStart: "Minimum surplus to start",
  maximumPower: "Maximum power",
  priority: "Priority",
  temperatureTarget: "Temperature target",
  peakPower: "Peak power",
  lowProductionAlerts: "Low production alerts",
  contractedPower: "Contracted power",
  allowExport: "Allow export",
  exportLimit: "Export limit",
  minimumSoc: "Minimum SoC",
  maximumSoc: "Maximum SoC",
  chargeFromGrid: "Charge from grid",
  highConsumptionAlert: "High consumption alert",
  capacity: "Capacity",
  lowLevelAlert: "Low level alert",
  autoFillFromWell: "Auto-fill from well",
  useForIrrigation: "Use for irrigation",
  solarSurplus: "Solar surplus",
  schedule: "Schedule",
  alwaysOn: "Always on",
  selfConsumption: "Self-consumption",
  backup: "Backup",
  timeOfUse: "Time of use",
  itemOutdoor: "Outdoors",
  itemBatteriesCloset: "Batteries closet",
  itemElectronicsCloset: "Electronics closet",
  itemWaterHeater: "Water heater",
  itemTank: "Tank",
  itemPond: "Pond",
  itemWellPump: "Well pump",
  itemIrrigationPump: "Irrigation pump",
  itemCarCharger: "Car charger",
  itemInfraredStove: "Infrared stove",
  itemPoolPump: "Pool pump",
} as const;

export type MessageKey = keyof typeof english;

const catalan: Record<MessageKey, string> = {
  appName: "Ca l'espiga",
  language: "Idioma",
  navOverview: "Resum",
  navEnergy: "Energia",
  navWater: "Aigua",
  navLoads: "Consums",
  navTemperatures: "Temperatures",
  navigationMenu: "Menú de navegació",
  openNavigationMenu: "Obre el menú de navegació",
  pageNavigation: "Navegació de pàgines",
  notFoundTitle: "Pàgina no trobada",
  notFoundDescription: "La pàgina que busques no existeix o s'ha mogut.",
  pageLoadError: "No s'ha pogut carregar la pàgina",
  pageLoadErrorDescription:
    "S'ha produït un error. Pots provar de tornar a carregar la pàgina o anar a l'inici.",
  tryAgain: "Torna-ho a provar",
  goHome: "Ves a l'inici",
  homeDescription: "Tauler de domòtica per a energia, aigua i consums",
  overviewDescription: "Resum en directe d'energia, temperatures, aigua i consums automàtics.",
  energyDescription: "Flux d'energia detallat entre plaques solars, xarxa, bateria i casa.",
  waterDescription: "Nivell d'aigua i litres emmagatzemats al dipòsit i a la bassa.",
  loadsDescription: "Estat, potència i energia diària de cada consum gestionat automàticament.",
  temperaturesDescription: "Temperatures i estat dels controladors de la casa.",
  connectionTitle: "Connexió de dades de la casa: {status}",
  connectionConnecting: "Connectant",
  connectionLive: "En directe",
  connectionReconnecting: "Reconnectant",
  connectionOffline: "Desconnectat",
  connectionError: "Error de connexió",
  connectionMock: "Simulació en directe",
  overviewHint: "Lectures en directe de la casa",
  energyHint: "Selecciona un element per veure'n l'historial i la configuració",
  waterHint: "Selecciona un dipòsit per veure'n l'historial i la configuració",
  loadsHint: "Selecciona un dispositiu per veure'n l'historial i la configuració",
  temperaturesHint:
    "Selecciona una lectura per veure'n l'historial; els dispositius configurables també tenen paràmetres",
  details: "Detalls →",
  energyFlow: "Flux d'energia",
  solar: "Solar",
  grid: "Xarxa",
  battery: "Bateria",
  home: "Casa",
  exporting: "Exportant",
  consuming: "Consumint",
  noGridFlow: "Sense flux de xarxa",
  charging: "Carregant",
  discharging: "Descarregant",
  charged: "Carregat",
  discharged: "Descarregat",
  discarded: "Descartada",
  today: "Avui",
  import: "Importats",
  export: "Exportats",
  from: "de",
  to: "cap a",
  noFlow: "Sense flux",
  temperatures: "Temperatures",
  waterStorage: "Reserva d'aigua",
  automaticLoads: "Consums automàtics",
  on: "activada",
  off: "desactivada",
  fanOn: "ON",
  fanOff: "OFF",
  close: "Tanca",
  previousSlide: "Diapositiva anterior",
  nextSlide: "Diapositiva següent",
  carousel: "carrusel",
  slide: "diapositiva",
  pagination: "Paginació",
  goToPreviousPage: "Ves a la pàgina anterior",
  goToNextPage: "Ves a la pàgina següent",
  previous: "Anterior",
  next: "Següent",
  morePages: "Més pàgines",
  breadcrumb: "Camí de navegació",
  more: "Més",
  sidebar: "Barra lateral",
  mobileSidebarDescription: "Mostra la barra lateral per a dispositius mòbils.",
  toggleSidebar: "Mostra o amaga la barra lateral",
  allPumpsIdle: "Totes les bombes estan aturades",
  level: "Nivell",
  of: "de",
  statusSyncing: "Sincronitzant",
  statusWarning: "Avís",
  statusError: "Error",
  period: "Període",
  period24Hours: "24 h",
  period7Days: "7 dies",
  period30Days: "30 dies",
  settingsTitle: "Configuració: {name}",
  settingsDescription: "Els canvis s'apliquen a l'automatització d'aquest dispositiu.",
  loadingSettings: "S'està carregant la configuració…",
  settingsLoadFailed: "No s'ha pogut carregar la configuració.",
  settingsSaveFailed: "No s'ha pogut desar la configuració. Torna-ho a provar.",
  settingsTemporarilyUnavailable:
    "No s'ha pogut desar la configuració ara mateix. Torna-ho a provar d'aquí a uns moments.",
  settingsChangedReloaded:
    "La configuració ha canviat. S'han carregat els valors més recents; revisa'ls i torna a desar.",
  settingsReloadFailed:
    "La configuració ha canviat, però no s'han pogut carregar els valors més recents.",
  settingsValidationFailedRange: "El valor ha d'estar en el rang {min} - {max}",
  batteryFanMode: "Mode del ventilador de bateries",
  modeAutomatic: "Automàtic",
  modeOn: "Activat",
  modeOff: "Desactivat",
  cancel: "Cancel·la",
  save: "Desa",
  settingsSaved: "S'ha desat la configuració ({name})",
  todayEnergy: "Avui {value} kWh",
  chartDayHour: "D{day} a les {hour} h",
  chartDay: "Dia {day}",
  stateOn: "activat",
  stateOff: "desactivat",
  stateDisabled: "inhabilitat",
  stateHot: "calent",
  stateCold: "fred",
  solarProduction: "Producció solar",
  gridPower: "Potència de xarxa (+importació / −exportació)",
  batteryStateOfCharge: "Nivell de càrrega de la bateria",
  homeConsumption: "Consum de la casa",
  tankLevel: "Nivell del dipòsit",
  pondLevel: "Nivell de la bassa",
  carChargerPower: "Potència del carregador del cotxe",
  waterHeaterPower: "Potència de l'escalfador d'aigua",
  infraredStovePower: "Potència de l'estufa d'infrarojos",
  poolPumpPower: "Potència de la bomba de la piscina",
  outdoorTemperature: "Temperatura exterior",
  batteriesClosetTemperature: "Temperatura de l'armari de bateries",
  electronicsClosetTemperature: "Temperatura de l'armari d'electrònica",
  batteryTemperature: "Temperatura de la bateria",
  waterHeaterTemperature: "Temperatura de l'escalfador d'aigua",
  automaticControl: "Control automàtic",
  mode: "Mode",
  minimumSurplusToStart: "Excedent mínim per iniciar",
  maximumPower: "Potència màxima",
  priority: "Prioritat",
  temperatureTarget: "Temperatura objectiu",
  peakPower: "Potència pic",
  lowProductionAlerts: "Avisos de baixa producció",
  contractedPower: "Potència contractada",
  allowExport: "Permet l'exportació",
  exportLimit: "Límit d'exportació",
  minimumSoc: "Nivell de càrrega mínim",
  maximumSoc: "Nivell de càrrega màxim",
  chargeFromGrid: "Carrega des de la xarxa",
  highConsumptionAlert: "Avís de consum elevat",
  capacity: "Capacitat",
  lowLevelAlert: "Avís de nivell baix",
  autoFillFromWell: "Omple automàticament des del pou",
  useForIrrigation: "Utilitza per al reg",
  solarSurplus: "Excedent solar",
  schedule: "Horari",
  alwaysOn: "Sempre activat",
  selfConsumption: "Autoconsum",
  backup: "Reserva",
  timeOfUse: "Període horari",
  itemOutdoor: "Exterior",
  itemBatteriesCloset: "Armari de bateries",
  itemElectronicsCloset: "Armari d'electrònica",
  itemWaterHeater: "Escalfador d'aigua",
  itemTank: "Dipòsit",
  itemPond: "Bassa",
  itemWellPump: "Bomba del pou",
  itemIrrigationPump: "Bomba de reg",
  itemCarCharger: "Carregador del cotxe",
  itemInfraredStove: "Estufa d'infrarojos",
  itemPoolPump: "Bomba de la piscina",
};

const messages: Record<Language, Record<MessageKey, string>> = {
  en: english,
  ca: catalan,
};

export type Language = "en" | "ca";

export function getMessage(
  language: Language,
  key: MessageKey,
  values: Record<string, string | number> = {},
): string {
  let text = messages[language][key];
  for (const [name, value] of Object.entries(values))
    text = text.replaceAll(`{${name}}`, String(value));
  return text;
}

const itemMessages: Record<string, MessageKey> = {
  outdoor: "itemOutdoor",
  "batteries-closet": "itemBatteriesCloset",
  "electronics-closet": "itemElectronicsCloset",
  "battery-temperature": "battery",
  "water-heater": "itemWaterHeater",
  tank: "itemTank",
  pond: "itemPond",
  well: "itemWellPump",
  irrigation: "itemIrrigationPump",
  car: "itemCarCharger",
  heater: "itemWaterHeater",
  stove: "itemInfraredStove",
  pool: "itemPoolPump",
};

type I18nContextValue = {
  language: Language;
  setLanguage: (language: Language) => void;
};

const I18nContext = createContext<I18nContextValue>({
  language: "ca",
  setLanguage: () => {},
});
const LANGUAGE_STORAGE_KEY = "homeflow-language";

export function I18nProvider({ children }: { children: ReactNode }) {
  const [storedLanguage, setStoredLanguage] = useState<Language | null>(null);
  const language = storedLanguage ?? "ca";

  useEffect(() => {
    const savedLanguage = window.localStorage.getItem(LANGUAGE_STORAGE_KEY);
    if (savedLanguage === "ca" || savedLanguage === "en") setStoredLanguage(savedLanguage);
  }, []);

  useEffect(() => {
    document.documentElement.lang = language;
    if (storedLanguage) window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  }, [language, storedLanguage]);

  return (
    <I18nContext.Provider
      value={{ language, setLanguage: (nextLanguage) => setStoredLanguage(nextLanguage) }}
    >
      {children}
    </I18nContext.Provider>
  );
}

export function useI18n() {
  const context = useContext(I18nContext);

  const t = (key: MessageKey, values: Record<string, string | number> = {}) => {
    return getMessage(context.language, key, values);
  };

  const itemLabel = (id: string, fallbackLabel: string) => {
    const messageKey = itemMessages[id];
    return messageKey ? t(messageKey) : fallbackLabel;
  };

  return {
    language: context.language,
    locale: context.language === "ca" ? "ca-ES" : "en",
    setLanguage: context.setLanguage,
    t,
    itemLabel,
  };
}

export function LanguageSelector() {
  const { language, setLanguage, t } = useI18n();
  return (
    <div role="group" aria-label={t("language")} className="flex shrink-0 items-center text-xs">
      <button
        type="button"
        aria-pressed={language === "ca"}
        onClick={() => setLanguage("ca")}
        className="px-1 font-medium text-primary underline-offset-2 hover:underline"
      >
        CA
      </button>
      <span aria-hidden="true">/</span>
      <button
        type="button"
        aria-pressed={language === "en"}
        onClick={() => setLanguage("en")}
        className="px-1 font-medium text-primary underline-offset-2 hover:underline"
      >
        EN
      </button>
    </div>
  );
}
