#!/usr/bin/env node
// 生成 android/app/src/main/assets/name-zh.json
// key 一律来自 models.json 的 name 字段（逐字复制），value 为简体中文名。
// 用法: node tools/gen-name-zh.js [--check]
"use strict";

const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "..");
const MODELS = path.join(ROOT, "models.json");
const OUT = path.join(ROOT, "android/app/src/main/assets/name-zh.json");

// ── 学生 / 角色基础名 ────────────────────────────────────────────────
const BASE_ZH = {
  Airi: "爱莉",
  Akane: "茜",
  Akari: "明里",
  Akemi: "明美",
  Akira: "晶",
  Ako: "亚子",
  Anna: "安娜",
  Aoba: "青叶",
  Arisu: "爱丽丝",
  Aru: "阿露",
  Asuka: "明日香",
  Asuna: "明日奈",
  Atsuko: "敦子",
  Ayame: "菖蒲",
  Ayane: "绫音",
  Azusa: "梓",
  Cherino: "智惠理",
  Chiaki: "千明",
  Chihiro: "千寻",
  Chinatsu: "千夏",
  Chise: "千世",
  Eimi: "英美",
  Eri: "绘里",
  Erika: "绘里香",
  Erina: "绘里奈",
  Fubuki: "吹雪",
  Fuuka: "风香",
  Fuyu: "冬",
  Hanae: "花绘",
  Hanako: "花子",
  Hare: "晴",
  Haruka: "遥香",
  Haruna: "春奈",
  Hasumi: "羽留",
  "Hatsune Miku": "初音未来",
  Hibiki: "响",
  Hifumi: "日富美",
  Hikari: "光",
  Himari: "日鞠",
  Hina: "日奈",
  Hinata: "日向",
  Hiyori: "日和",
  Hoshino: "星野",
  Ibuki: "伊吹",
  Ichika: "一花",
  Iori: "伊织",
  Iroha: "伊吕波",
  Izumi: "泉",
  Izuna: "伊豆奈",
  Junko: "淳子",
  Juri: "茱莉",
  Kaede: "枫",
  Kaho: "佳穗",
  Kai: "海",
  Kanna: "神奈",
  Kanoe: "叶",
  Karin: "花凛",
  Kasumi: "霞",
  Kayoko: "佳代子",
  Kazusa: "和纱",
  Kei: "凯",
  Kikyou: "桔梗",
  Kirara: "绮罗罗",
  Kirino: "桐乃",
  Kisaki: "妃咲",
  Koharu: "小春",
  Kokona: "心奈",
  Kokoro: "心",
  Konoka: "此花",
  Kotama: "琴音",
  Kotone: "琴祢",
  Kotori: "小鸟",
  Koyuki: "小雪",
  Kurumi: "胡桃",
  Maki: "真纪",
  Makoto: "诚",
  Malkuth: "玛尔库特",
  Manami: "爱美",
  Mari: "玛丽",
  Marina: "玛丽娜",
  Mashiro: "真白",
  Megu: "惠",
  Meru: "梅露",
  Michiru: "满",
  Midori: "绿",
  Mika: "未花",
  Mimori: "三森",
  Mina: "美奈",
  Mine: "峰",
  Minori: "实里",
  "Misaka Mikoto": "御坂美琴",
  Misaki: "美咲",
  Miyako: "都子",
  Miyo: "澪",
  Miyu: "美优",
  Moe: "萌",
  Momiji: "红叶",
  Momoi: "桃井",
  Mutsuki: "无月",
  Nagisa: "渚",
  Nagusa: "名草",
  Natsu: "夏",
  Neru: "宁瑠",
  Niko: "尼可",
  Niya: "仁耶",
  Noa: "诺亚",
  Nodoka: "野乃花",
  Nonomi: "野宫",
  Nozomi: "望",
  Ohr: "奥尔",
  Otogi: "乙姬",
  Pina: "妃奈",
  Rabu: "拉布",
  Rana: "兰",
  Rei: "零",
  Reijo: "丽城",
  Reisa: "玲纱",
  Rena: "玲奈",
  Renge: "莲华",
  Rio: "莉音",
  Ritsu: "律",
  Rumi: "留美",
  Saki: "咲",
  Sakurako: "樱子",
  Saori: "纱织",
  "Saten Ruiko": "佐天泪子",
  Satsuki: "五月",
  Saya: "沙耶",
  Seia: "圣娅",
  Sena: "濑名",
  Serika: "芹香",
  Serina: "芹娜",
  Shigure: "时雨",
  Shimiko: "志美子",
  Shiroko: "白子",
  "Shiroko＊Terror": "白子＊恐怖",
  Shizuko: "静子",
  "Shokuhou Misaki": "食蜂操祈",
  Shun: "瞬",
  Subaru: "昴",
  Sumire: "菫",
  Suou: "苏芳",
  Suzumi: "铃美",
  Takane: "高峰",
  Toki: "时",
  Tomoe: "巴",
  Tsubaki: "椿",
  Tsukuyo: "月夜",
  Tsumugi: "纺",
  Tsurugi: "鹤城",
  Ui: "羽衣",
  Umika: "海香",
  Urara: "丽罗",
  Utaha: "歌原",
  Wakamo: "若藻",
  Yakumo: "八云",
  Yoshimi: "芳美",
  Yukari: "由香里",
  Yukino: "雪乃",
  Yuuka: "优香",
  Yuzu: "柚子",
};

// ── 非学生条目（NPC / 杂兵 / 载具 / Boss / 召唤物）─────────────────────
const SPECIAL_ZH = {
  "Genbu Store Food Truck": "玄武商店餐车",
  "Genbu Store Mob": "玄武商店杂兵",
  "Genryumon Mob": "玄龙门杂兵",
  "JTF Mob": "正义实现委员会杂兵",
  "Trinity Mob": "三一杂兵",
  "Material Development Club Member": "材料开发部成员",
  "Masked Kyogeki": "假面·狂击",
  "Rio's Bot": "莉音的机器人",
};

// ── 变体后缀 ─────────────────────────────────────────────────────────
const VARIANT_ZH = {
  Band: "乐队",
  "Bunny Girl": "兔女郎",
  "School Uniform": "校服",
  "New Year": "新年",
  Dress: "礼服",
  Battle: "战斗",
  Maid: "女仆",
  Swimsuit: "泳装",
  "Swimsuit (Kid)": "泳装（幼年）",
  Special: "特殊",
  Corrupted: "侵蚀",
  Racing: "赛车",
  "Hot Spring": "温泉",
  Bound: "束缚",
  Christmas: "圣诞",
  Camping: "野营",
  Sportswear: "运动服",
  Cheerleader: "啦啦队",
  Pajama: "睡衣",
  Terror: "恐怖",
  "Part-Timer": "打工",
  Carrier: "载具",
  "Carrier 2": "载具2",
  Prototype: "原型",
  Scenario: "剧情",
  "Scenario 1": "剧情1",
  "Scenario 2": "剧情2",
  Raid: "Raid",
  Idol: "偶像",
  Qipao: "旗袍",
  "Cut-in": "特写",
  "No Weapon": "无武器",
  Field: "野外",
  Guide: "向导",
  Magical: "魔法少女",
  Casual: "便服",
  Riding: "骑行",
  Boss: "Boss",
  Kid: "幼年",
  "Abi-Eshuh": "阿比埃舒",
  Cafe: "咖啡厅",
  Hovercraft: "气垫船",
  Mob: "杂兵",
  AR: "步枪",
  MG: "机枪",
  SG: "霰弹枪",
  HG: "手枪",
};

function translateVariant(variant) {
  if (!variant) return "";
  // 逗号分隔的复合变体：逐个翻译后用「、」连接
  const parts = variant.split(", ").map((p) => p.trim());
  const zh = parts.map((p) => {
    const direct = VARIANT_ZH[p];
    if (!direct) throw new Error(`未收录的变体: "${p}" (原始 variant: "${variant}")`);
    return direct;
  });
  return `（${zh.join("、")}）`;
}

function zhFor(model) {
  const special = SPECIAL_ZH[model.base];
  const baseZh = special || BASE_ZH[model.base];
  if (!baseZh) throw new Error(`未收录的基础名: "${model.base}" (来自 "${model.name}")`);
  return baseZh + translateVariant(model.variant);
}

// ── 主流程 ───────────────────────────────────────────────────────────
function build() {
  const data = JSON.parse(fs.readFileSync(MODELS, "utf8"));
  const models = data.models;
  if (!Array.isArray(models)) throw new Error("models.json 缺少 models 数组");

  const out = {};
  const problems = [];
  for (const m of models) {
    const name = m.name;
    if (typeof name !== "string" || !name) {
      problems.push(`非法 name: ${JSON.stringify(m)}`);
      continue;
    }
    if (Object.prototype.hasOwnProperty.call(out, name)) {
      problems.push(`重复 name: "${name}"`);
      continue;
    }
    try {
      out[name] = zhFor(m);
    } catch (e) {
      problems.push(e.message);
    }
  }
  return { models, out, problems };
}

function write() {
  const { models, out, problems } = build();
  if (problems.length) {
    console.error("生成失败，存在未覆盖条目：");
    for (const p of problems) console.error("  - " + p);
    process.exit(1);
  }
  fs.mkdirSync(path.dirname(OUT), { recursive: true });
  // 保持 models.json 中的顺序，便于人工对照
  fs.writeFileSync(OUT, JSON.stringify(out, null, 2) + "\n", "utf8");
  console.log(`已写入 ${OUT}（${Object.keys(out).length} 条）`);
}

function check() {
  const { models, out } = build();
  const src = new Set(models.map((m) => m.name));
  const dst = new Set(Object.keys(out));

  const missing = [...src].filter((n) => !dst.has(n));
  const extra = [...dst].filter((n) => !src.has(n));
  const empty = [...dst].filter((n) => !String(out[n] || "").trim());
  const untranslated = [...dst].filter((n) => out[n] === n);

  // 同时校验落盘文件与内存结果一致（防止手改文件后与脚本脱节）
  let onDisk = null;
  try {
    onDisk = JSON.parse(fs.readFileSync(OUT, "utf8"));
  } catch (e) {
    onDisk = null;
  }
  const diskKeys = onDisk ? new Set(Object.keys(onDisk)) : new Set();
  const diskMissing = [...src].filter((n) => !diskKeys.has(n));
  const diskMismatch = onDisk
    ? [...src].filter((n) => diskKeys.has(n) && onDisk[n] !== out[n])
    : [];

  console.log("models.json name 条数 :", src.size);
  console.log("输出 key 条数        :", dst.size);
  console.log("缺失条数 (missing)   :", missing.length);
  console.log("多余条数 (extra)     :", extra.length);
  console.log("空值条数             :", empty.length);
  console.log("value 等于英文原名    :", untranslated.length);
  console.log("落盘文件存在         :", onDisk ? "是" : "否");
  console.log("落盘缺失条数         :", diskMissing.length);
  console.log("落盘与脚本不一致条数 :", diskMismatch.length);

  if (missing.length) console.log("\n缺失:", missing.slice(0, 50));
  if (extra.length) console.log("\n多余:", extra.slice(0, 50));
  if (empty.length) console.log("\n空值:", empty.slice(0, 50));
  if (untranslated.length) console.log("\n未翻译:", untranslated.slice(0, 50));
  if (diskMissing.length) console.log("\n落盘缺失:", diskMissing.slice(0, 50));
  if (diskMismatch.length) console.log("\n落盘不一致:", diskMismatch.slice(0, 50));

  const ok =
    missing.length === 0 &&
    extra.length === 0 &&
    empty.length === 0 &&
    diskMissing.length === 0 &&
    diskMismatch.length === 0;
  console.log("\n校验结果:", ok ? "通过 ✅" : "未通过 ❌");
  process.exit(ok ? 0 : 1);
}

if (process.argv.includes("--check")) check();
else write();
