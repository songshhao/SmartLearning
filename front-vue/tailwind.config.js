/**
 * 文件说明：Tailwind 主题配置，扩展颜色、字体与圆角等设计令牌。
 */

/** @type {import('tailwindcss').Config} */
export default {
    content: [
        "./index.html",
        "./src/**/*.{vue,js,ts,jsx,tsx}",
    ],
    darkMode: "class",
    theme: {
        extend: {
            colors: {
                "primary": "#137fec",
                "background-light": "#f6f7f8",
                "background-dark": "#020617", // updated to match data-dense suggestion
                "sidebar-dark": "#001529",
                "sidebar-hover": "#137fec",
            },
            fontFamily: {
                "display": ["Inter", "sans-serif"],
                "data": ["Fira Sans", "sans-serif"],
                "code": ["Fira Code", "monospace"]
            },
            borderRadius: {
                "DEFAULT": "0.25rem",
                "lg": "0.5rem",
                "xl": "0.75rem",
                "full": "9999px"
            },
        },
    },
    plugins: [],
}
