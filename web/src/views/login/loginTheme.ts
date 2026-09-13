export type LoginVisualMode = 'isometric' | 'editorial'

export const LOGIN_VISUAL_MODE_KEY = 'slim-admin-login-mode'

export interface CubeSolidPalette {
  topStart: string
  topEnd: string
  leftStart: string
  leftEnd: string
  rightStart: string
  rightEnd: string
  edge: string
  spine: string
}

export interface CubeWirePalette {
  top: string
  left: string
  right: string
}

export interface LoginThemePalette {
  bgGradient: string
  glowTop: string
  glowTopMid: string
  glowStage: string
  glowStageMid: string
  glowBottom: string
  glowBottomMid: string
  auroraMid: string
  gridStroke: string
  cubeShadow: string
  cube1: CubeSolidPalette
  cube2: CubeSolidPalette
  cube3: CubeWirePalette
  cube4: CubeWirePalette

  logoTop: string
  logoLeft: string
  logoRight: string
  logoCaptionColor: string
  statusDot: string
  statusDotRing: string
  badgeDot: string
  badgeDotRing: string
  badgeText: string
  heroTitleEnd: string
  heroDesc: string
  pillDot: string
  footerColor: string

  groundShadow: string
  outerRingStroke: string
  bridgeBase: string
  bridgePulse: string
  bridgeSub: string
  satTopStart: string
  satTopEnd: string
  satLeftStart: string
  satLeftEnd: string
  satRightStart: string
  satRightEnd: string
  satEdge: string
  satRing: string
  baseTopStart: string
  baseTopMid: string
  baseTopEnd: string
  baseLeftStart: string
  baseLeftEnd: string
  baseRightStart: string
  baseRightEnd: string
  baseEdgeBack: string
  baseEdgeFront: string
  baseSpine: string
  deckTopStart: string
  deckTopEnd: string
  deckStroke: string
  circuitPrimary: string
  circuitPrimaryPulse: string
  circuitSecondary: string
  circuitSecondaryPulse: string
  nodeDot1: string
  nodeDot2: string
  nodeDot3: string
  led1: string
  led2: string
  holoBase: string
  holoRing: string
  holoCore: string
  holoBeamMid: string
  holoBeamEnd: string
  crystalTop: string
  crystalLeft: string
  crystalRight: string
  crystalOrbit: string
  screenBackFill: string
  screenBackStroke: string
  screenBgStart: string
  screenBgMid: string
  screenBgEnd: string
  screenHeaderStart: string
  screenHeaderEnd: string
  screenDot1: string
  screenDot2: string
  screenDot3: string
  chartBorder: string
  chartGrid: string
  chartAreaStart: string
  chartAreaMid: string
  chartStrokeStart: string
  chartStrokeMid: string
  chartStrokeEnd: string
  ringTrack: string
  ringArc: string
  metricBar1: string
  metricBar2: string
  metricBar3: string
  metricSub: string
  shieldCardEnd: string
  shieldStroke: string
  shieldRing: string
  shieldFillStart: string
  shieldFillEnd: string
  miniCardEnd: string
  miniAccent: string
  bars: [string, string, string, string, string, string]
  particles: [string, string, string, string, string]

  primary: string
  primaryRing: string
  cardSurface: string
  cardTopBar: string
  frameShadowStrong: string
  frameShadowSoft: string
  btnGradient: string
  btnShadow: string
  btnShadowHover: string
  inputBg: string
  inputBgHover: string
  inputBorder: string
  inputBorderHover: string
}

export interface EditorialThemePalette {
  skyTop: string
  skyMid: string
  skyGlow: string
  skyBot: string
  towerBackTop: string
  towerBackBot: string
  towerLitTop: string
  towerLitBot: string
  towerDarkTop: string
  towerDarkBot: string
  concreteTop: string
  concreteBot: string
  ruleColor: string
  ctaBg: string
  ctaHover: string
  accentText: string
}

/** 全景等距登录页固定默认色板 */
export const DEFAULT_LOGIN_PALETTE: LoginThemePalette = {
  bgGradient:
    'radial-gradient(circle at 16% 20%, rgba(96, 165, 250, 0.36), transparent 44%), radial-gradient(circle at 86% 80%, rgba(49, 46, 129, 0.56), transparent 52%), linear-gradient(132deg, #163799 0%, #2152dc 42%, #2b64f4 72%, #1e3aa8 100%)',
  glowTop: 'rgba(125, 211, 252, 0.34)',
  glowTopMid: 'rgba(125, 211, 252, 0.12)',
  glowStage: 'rgba(56, 189, 248, 0.24)',
  glowStageMid: 'rgba(56, 189, 248, 0.08)',
  glowBottom: 'rgba(67, 56, 202, 0.44)',
  glowBottomMid: 'rgba(67, 56, 202, 0.16)',
  auroraMid: 'rgba(186, 230, 253, 0.085)',
  gridStroke: 'rgba(255, 255, 255, 0.07)',
  cubeShadow: 'rgba(10, 22, 68, 0.28)',
  cube1: {
    topStart: '#e0f2fe',
    topEnd: '#60a5fa',
    leftStart: '#3b82f6',
    leftEnd: '#1d4ed8',
    rightStart: '#2563eb',
    rightEnd: '#1e3a8a',
    edge: '#ffffff',
    spine: '#93c5fd'
  },
  cube2: {
    topStart: '#bae6fd',
    topEnd: '#818cf8',
    leftStart: '#6366f1',
    leftEnd: '#3730a3',
    rightStart: '#4338ca',
    rightEnd: '#1e1b4b',
    edge: '#e0f2fe',
    spine: '#c7d2fe'
  },
  cube3: { top: '#ffffff', left: '#93c5fd', right: '#38bdf8' },
  cube4: { top: '#e0f2fe', left: '#60a5fa', right: '#818cf8' },

  logoTop: '#60a5fa',
  logoLeft: '#2563eb',
  logoRight: '#1e40af',
  logoCaptionColor: 'rgba(219, 234, 254, 0.84)',
  statusDot: '#34d399',
  statusDotRing: 'rgba(52, 211, 153, 0.26)',
  badgeDot: '#38bdf8',
  badgeDotRing: 'rgba(56, 189, 248, 0.26)',
  badgeText: '#e0f2fe',
  heroTitleEnd: '#dbeafe',
  heroDesc: 'rgba(219, 234, 254, 0.86)',
  pillDot: '#7dd3fc',
  footerColor: 'rgba(219, 234, 254, 0.64)',

  groundShadow: '#0b1648',
  outerRingStroke: '#93c5fd',
  bridgeBase: '#38bdf8',
  bridgePulse: '#bae6fd',
  bridgeSub: '#60a5fa',
  satTopStart: '#60a5fa',
  satTopEnd: '#3730a3',
  satLeftStart: '#3b5be8',
  satLeftEnd: '#1e2a78',
  satRightStart: '#26338f',
  satRightEnd: '#13194a',
  satEdge: '#93c5fd',
  satRing: '#7dd3fc',
  baseTopStart: '#4f6ef7',
  baseTopMid: '#3751d9',
  baseTopEnd: '#28389e',
  baseLeftStart: '#3b4fd8',
  baseLeftEnd: '#1e2a78',
  baseRightStart: '#26338f',
  baseRightEnd: '#141b52',
  baseEdgeBack: '#93c5fd',
  baseEdgeFront: '#7dd3fc',
  baseSpine: '#60a5fa',
  deckTopStart: '#7aa2ff',
  deckTopEnd: '#3b5be8',
  deckStroke: '#93c5fd',
  circuitPrimary: '#38bdf8',
  circuitPrimaryPulse: '#7dd3fc',
  circuitSecondary: '#818cf8',
  circuitSecondaryPulse: '#c7d2fe',
  nodeDot1: '#7dd3fc',
  nodeDot2: '#38bdf8',
  nodeDot3: '#c7d2fe',
  led1: '#38bdf8',
  led2: '#93c5fd',
  holoBase: '#38bdf8',
  holoRing: '#7dd3fc',
  holoCore: '#bae6fd',
  holoBeamMid: '#38bdf8',
  holoBeamEnd: '#7dd3fc',
  crystalTop: '#e0f2fe',
  crystalLeft: '#38bdf8',
  crystalRight: '#2563eb',
  crystalOrbit: '#bae6fd',
  screenBackFill: '#1e3a8a',
  screenBackStroke: '#93c5fd',
  screenBgStart: '#f0f9ff',
  screenBgMid: '#dbeafe',
  screenBgEnd: '#bfdbfe',
  screenHeaderStart: '#1e3a8a',
  screenHeaderEnd: '#2563eb',
  screenDot1: '#93c5fd',
  screenDot2: '#38bdf8',
  screenDot3: '#e0f2fe',
  chartBorder: '#bfdbfe',
  chartGrid: '#dbeafe',
  chartAreaStart: '#38bdf8',
  chartAreaMid: '#3b82f6',
  chartStrokeStart: '#2563eb',
  chartStrokeMid: '#0ea5e9',
  chartStrokeEnd: '#38bdf8',
  ringTrack: '#dbeafe',
  ringArc: '#2563eb',
  metricBar1: '#2563eb',
  metricBar2: '#0ea5e9',
  metricBar3: '#4f46e5',
  metricSub: '#93c5fd',
  shieldCardEnd: '#60a5fa',
  shieldStroke: '#bae6fd',
  shieldRing: '#7dd3fc',
  shieldFillStart: '#7dd3fc',
  shieldFillEnd: '#2563eb',
  miniCardEnd: '#e0f2fe',
  miniAccent: '#2563eb',
  bars: ['#93c5fd', '#60a5fa', '#3b82f6', '#2563eb', '#0ea5e9', '#38bdf8'],
  particles: ['#bae6fd', '#7dd3fc', '#fde047', '#ffffff', '#e0f2fe'],

  primary: '#2563eb',
  primaryRing: 'rgba(37, 99, 235, 0.14)',
  cardSurface: '#ffffff',
  cardTopBar: 'linear-gradient(90deg, #2563eb 0%, #38bdf8 55%, #4f46e5 100%)',
  frameShadowStrong: 'rgba(9, 20, 66, 0.45)',
  frameShadowSoft: 'rgba(9, 20, 66, 0.22)',
  btnGradient: 'linear-gradient(135deg, #1d4ed8 0%, #2563eb 54%, #3b82f6 100%)',
  btnShadow: 'rgba(37, 99, 235, 0.45)',
  btnShadowHover: 'rgba(37, 99, 235, 0.54)',
  inputBg: '#f8fafc',
  inputBgHover: '#f1f5f9',
  inputBorder: '#e2e8f0',
  inputBorderHover: '#cbd5e1'
}

/** 建筑光影登录页固定默认色板 */
export const DEFAULT_EDITORIAL_PALETTE: EditorialThemePalette = {
  skyTop: '#122032',
  skyMid: '#1e334a',
  skyGlow: '#2c4660',
  skyBot: '#1a2c40',
  towerBackTop: '#324e6b',
  towerBackBot: '#18293d',
  towerLitTop: '#56728c',
  towerLitBot: '#21364c',
  towerDarkTop: '#162537',
  towerDarkBot: '#0c1624',
  concreteTop: '#203347',
  concreteBot: '#101c2b',
  ruleColor: '#e2c99b',
  ctaBg: '#132544',
  ctaHover: '#1d3661',
  accentText: '#132544'
}

/** 登录页局部 CSS 变量（覆盖全景等距与建筑光影两种视觉风格） */
export const LOGIN_CSS_VARS: Record<string, string> = {
  '--lg-bg-gradient': DEFAULT_LOGIN_PALETTE.bgGradient,
  '--lg-glow-top': DEFAULT_LOGIN_PALETTE.glowTop,
  '--lg-glow-top-mid': DEFAULT_LOGIN_PALETTE.glowTopMid,
  '--lg-glow-stage': DEFAULT_LOGIN_PALETTE.glowStage,
  '--lg-glow-stage-mid': DEFAULT_LOGIN_PALETTE.glowStageMid,
  '--lg-glow-bottom': DEFAULT_LOGIN_PALETTE.glowBottom,
  '--lg-glow-bottom-mid': DEFAULT_LOGIN_PALETTE.glowBottomMid,
  '--lg-aurora-mid': DEFAULT_LOGIN_PALETTE.auroraMid,
  '--lg-cube-shadow': DEFAULT_LOGIN_PALETTE.cubeShadow,
  '--lg-logo-caption': DEFAULT_LOGIN_PALETTE.logoCaptionColor,
  '--lg-status-dot': DEFAULT_LOGIN_PALETTE.statusDot,
  '--lg-status-dot-ring': DEFAULT_LOGIN_PALETTE.statusDotRing,
  '--lg-badge-dot': DEFAULT_LOGIN_PALETTE.badgeDot,
  '--lg-badge-dot-ring': DEFAULT_LOGIN_PALETTE.badgeDotRing,
  '--lg-badge-text': DEFAULT_LOGIN_PALETTE.badgeText,
  '--lg-hero-title-end': DEFAULT_LOGIN_PALETTE.heroTitleEnd,
  '--lg-hero-desc': DEFAULT_LOGIN_PALETTE.heroDesc,
  '--lg-pill-dot': DEFAULT_LOGIN_PALETTE.pillDot,
  '--lg-footer-color': DEFAULT_LOGIN_PALETTE.footerColor,
  '--lg-primary': DEFAULT_LOGIN_PALETTE.primary,
  '--lg-primary-ring': DEFAULT_LOGIN_PALETTE.primaryRing,
  '--lg-card-surface': DEFAULT_LOGIN_PALETTE.cardSurface,
  '--lg-card-top-bar': DEFAULT_LOGIN_PALETTE.cardTopBar,
  '--lg-frame-shadow-strong': DEFAULT_LOGIN_PALETTE.frameShadowStrong,
  '--lg-frame-shadow-soft': DEFAULT_LOGIN_PALETTE.frameShadowSoft,
  '--lg-btn-gradient': DEFAULT_LOGIN_PALETTE.btnGradient,
  '--lg-btn-shadow': DEFAULT_LOGIN_PALETTE.btnShadow,
  '--lg-btn-shadow-hover': DEFAULT_LOGIN_PALETTE.btnShadowHover,
  '--lg-input-bg': DEFAULT_LOGIN_PALETTE.inputBg,
  '--lg-input-bg-hover': DEFAULT_LOGIN_PALETTE.inputBgHover,
  '--lg-input-border': DEFAULT_LOGIN_PALETTE.inputBorder,
  '--lg-input-border-hover': DEFAULT_LOGIN_PALETTE.inputBorderHover,

  '--ed-bg': DEFAULT_EDITORIAL_PALETTE.skyTop,
  '--ed-rule': DEFAULT_EDITORIAL_PALETTE.ruleColor,
  '--ed-cta': DEFAULT_EDITORIAL_PALETTE.ctaBg,
  '--ed-cta-hover': DEFAULT_EDITORIAL_PALETTE.ctaHover,
  '--ed-accent': DEFAULT_EDITORIAL_PALETTE.accentText,
  '--ed-focus-ring': `color-mix(in oklab, ${DEFAULT_EDITORIAL_PALETTE.accentText} 16%, transparent)`
}
