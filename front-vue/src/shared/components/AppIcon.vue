<script setup>
import { computed, useAttrs } from 'vue'
import {
  Bold,
  ArrowLeft,
  ArrowRight,
  ArrowUpRight,
  Badge,
  BarChart3,
  Bell,
  BookOpen,
  Bookmark,
  Bot,
  Brain,
  CalendarDays,
  ChartColumnBig,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  CircleHelp,
  CirclePlus,
  Clapperboard,
  Clock3,
  Code,
  Compass,
  Eye,
  EyeOff,
  Expand,
  FileQuestion,
  FileText,
  Flame,
  GraduationCap,
  Heading1,
  Heart,
  House,
  Image,
  Info,
  Italic,
  LayoutDashboard,
  Link,
  List,
  ListOrdered,
  LoaderCircle,
  Lock,
  LogIn,
  LogOut,
  Laugh,
  Mail,
  Map,
  Megaphone,
  MessageCircle,
  MessagesSquare,
  Minus,
  MonitorSmartphone,
  Newspaper,
  Palette,
  Play,
  PlayCircle,
  Plus,
  Quote,
  RefreshCw,
  Reply,
  Rocket,
  Rss,
  Save,
  Search,
  Send,
  Settings,
  Share2,
  Shield,
  ShieldCheck,
  Trash2,
  CheckCheck,
  Smile,
  Sparkles,
  SquareTerminal,
  SquarePen,
  Strikethrough,
  Shrink,
  Tag,
  TrendingUp,
  Underline,
  UserPlus,
  UserRound,
  UsersRound,
  WandSparkles,
  Workflow,
  X
} from 'lucide-vue-next'

defineOptions({
  inheritAttrs: false
})

const props = defineProps({
  name: {
    type: String,
    default: ''
  },
  strokeWidth: {
    type: [String, Number],
    default: 2
  }
})

const attrs = useAttrs()

const iconMap = {
  add: Plus,
  add_circle: CirclePlus,
  analytics: ChartColumnBig,
  article: FileText,
  arrow_back: ArrowLeft,
  arrow_forward: ArrowRight,
  arrow_outward: ArrowUpRight,
  auto_awesome: Sparkles,
  auto_fix_high: WandSparkles,
  auto_stories: BookOpen,
  autorenew: LoaderCircle,
  badge: Badge,
  bookmark: Bookmark,
  calendar_month: CalendarDays,
  campaign: Megaphone,
  chat: MessageCircle,
  chat_bubble: MessageCircle,
  chevron_left: ChevronLeft,
  chevron_right: ChevronRight,
  close: X,
  code: Code,
  dashboard: LayoutDashboard,
  dashboard_customize: LayoutDashboard,
  delete: Trash2,
  description: FileText,
  devices: MonitorSmartphone,
  done_all: CheckCheck,
  edit_note: SquarePen,
  edit_square: SquarePen,
  expand_more: ChevronDown,
  explore: Compass,
  fact_check: ShieldCheck,
  favorite: Heart,
  fullscreen: Expand,
  fullscreen_exit: Shrink,
  format_bold: Bold,
  format_italic: Italic,
  format_list_bulleted: List,
  format_list_numbered: ListOrdered,
  format_quote: Quote,
  format_underlined: Underline,
  forum: MessagesSquare,
  group: UsersRound,
  group_add: UserPlus,
  groups: UsersRound,
  home: House,
  hub: Workflow,
  horizontal_rule: Minus,
  info: Info,
  insights: BarChart3,
  image: Image,
  label: Tag,
  link: Link,
  local_fire_department: Flame,
  lock: Lock,
  login: LogIn,
  logout: LogOut,
  mail: Mail,
  map: Map,
  mood: Laugh,
  movie: Clapperboard,
  newspaper: Newspaper,
  notifications: Bell,
  open_in_new: ArrowUpRight,
  person: UserRound,
  person_add: UserPlus,
  play_arrow: Play,
  play_circle: PlayCircle,
  psychology: Brain,
  quiz: FileQuestion,
  refresh: RefreshCw,
  reply: Reply,
  rocket_launch: Rocket,
  rss_feed: Rss,
  save: Save,
  schedule: Clock3,
  school: GraduationCap,
  search: Search,
  security: ShieldCheck,
  send: Send,
  settings: Settings,
  share: Share2,
  shield: Shield,
  smart_toy: Bot,
  style: Palette,
  strikethrough_s: Strikethrough,
  terminal: SquareTerminal,
  title: Heading1,
  trending_up: TrendingUp,
  verified_user: ShieldCheck,
  visibility: Eye,
  visibility_off: EyeOff
}

const normalizedName = computed(() => String(props.name || '').trim().toLowerCase())
const iconComponent = computed(() => iconMap[normalizedName.value] || CircleHelp)
</script>

<template>
  <component
    :is="iconComponent"
    v-bind="attrs"
    :stroke-width="strokeWidth"
    class="sl-app-icon"
    aria-hidden="true"
  />
</template>

<style scoped>
.sl-app-icon {
  width: 1em;
  height: 1em;
  min-width: 1em;
  min-height: 1em;
  display: inline-block;
  vertical-align: -0.125em;
  flex-shrink: 0;
}
</style>
