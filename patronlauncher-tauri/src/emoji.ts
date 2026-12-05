// Emoji seçicinin verisi (tamamen yerel: hiçbir dış servise istek gitmez). Sitedeki listenin kopyası
// (PatronLauncherWeb/src/lib/social/emoji.ts); birini değiştirirsen ötekini de güncelle.

export interface EmojiGroup {
  id: 'recent' | 'smileys' | 'people' | 'hearts' | 'animals' | 'food' | 'activity' | 'travel' | 'objects' | 'symbols';
  icon: string;
  list: string[];
}

const split = (s: string) => [...new Intl.Segmenter(undefined, { granularity: 'grapheme' }).segment(s)].map((x) => x.segment).filter((x) => x.trim());

export const EMOJI: EmojiGroup[] = [
  { id: 'smileys', icon: '😀', list: split('😀😃😄😁😆😅🤣😂🙂🙃😉😊😇🥰😍🤩😘😗😚😙😋😛😜🤪😝🤑🤗🤭🤫🤔🤐🤨😐😑😶😏😒🙄😬😮‍💨🤥😌😔😪🤤😴😷🤒🤕🤢🤮🥵🥶🥴😵🤯🤠🥳😎🤓🧐😕😟🙁😮😯😲😳🥺😦😧😨😰😥😢😭😱😖😣😞😓😩😫🥱😤😡😠🤬😈👿💀☠️💩🤡👹👺👻👽👾🤖😺😸😹😻😼😽🙀😿😾') },
  { id: 'people', icon: '👋', list: split('👋🤚🖐️✋🖖👌🤌🤏✌️🤞🤟🤘🤙👈👉👆👇☝️👍👎✊👊🤛🤜👏🙌👐🤲🤝🙏✍️💪🦾🧠👀👁️👅👄🫶🙋🙆🙅🤷🤦🙇💁🧏👶🧒👦👧🧑👨👩🧓👴👵👮🕵️💂🥷👷🤴👸🧙🧚🧛🧜🧝🧞🧟🦸🦹🏃🚶💃🕺👯🧘') },
  { id: 'hearts', icon: '❤️', list: split('❤️🧡💛💚💙💜🖤🤍🤎💔❣️💕💞💓💗💖💘💝💟❤️‍🔥❤️‍🩹💋💌💯💢💥💫💦💨🕳️💬💭💤') },
  { id: 'animals', icon: '🐱', list: split('🐶🐱🐭🐹🐰🦊🐻🐼🐨🐯🦁🐮🐷🐸🐵🙈🙉🙊🐔🐧🐦🐤🦆🦅🦉🦇🐺🐗🐴🦄🐝🐛🦋🐌🐞🐜🕷️🦂🐢🐍🦎🐙🦑🦀🐡🐠🐟🐬🐳🐋🦈🐊🐅🐆🦓🦍🐘🦛🦏🐪🦒🦘🐃🐄🐎🐖🐏🐑🐐🦌🐕🐈🐓🦃🦚🦜🦢🐇🦝🦨🦡🦦🦥🐁🐀🐿️🦔🐉🌵🎄🌲🌳🌴🌱🌿☘️🍀🍁🍂🍃🍄🌷🌹🥀🌺🌸🌼🌻') },
  { id: 'food', icon: '🍕', list: split('🍏🍎🍐🍊🍋🍌🍉🍇🍓🫐🍈🍒🍑🥭🍍🥥🥝🍅🍆🥑🥦🥬🥒🌶️🌽🥕🧄🧅🥔🍠🥐🥯🍞🥖🧀🥚🍳🧈🥞🧇🥓🥩🍗🍖🌭🍔🍟🍕🥪🌮🌯🥗🍝🍜🍲🍛🍣🍱🥟🍤🍙🍚🍘🍥🍢🍡🍧🍨🍦🥧🧁🍰🎂🍮🍭🍬🍫🍿🍩🍪🥛☕🍵🧃🥤🧋🍺🍻🥂🍷🧉🧊') },
  { id: 'activity', icon: '🎮', list: split('🎮🕹️🎲♟️🧩🎯🎳🎰⚽🏀🏈⚾🥎🎾🏐🏉🥏🎱🏓🏸🏒🏑🥍🏏⛳🪁🏹🎣🤿🥊🥋🎽🛹🛼🛷⛸️🥌🎿⛷️🏂🏋️🤸⛹️🤺🏆🥇🥈🥉🏅🎖️🎗️🎫🎟️🎪🎭🎨🎬🎤🎧🎼🎹🥁🎷🎺🎸🪕🎻') },
  { id: 'travel', icon: '🚀', list: split('🚗🚕🚙🚌🏎️🚓🚑🚒🚐🛻🚚🚜🏍️🛵🚲🛴🚨🚔🚘🚖✈️🛩️🚀🛸🚁⛵🚤🛳️⚓🗺️🗿🗽🗼🏰🏯🏟️🎡🎢🎠⛲🏖️🏝️🏜️🌋⛰️🏔️🗻🏕️🏠🏡🏘️🏗️🏭🏢🏬🏥🏦🏨🏪🏫⛪🕌🌅🌄🌠🎇🎆🌇🌆🏙️🌃🌌🌉🌁🌍🌎🌏🌙⭐🌟✨⚡🔥🌈☀️⛅☁️🌧️⛈️❄️☃️⛄🌊') },
  { id: 'objects', icon: '💡', list: split('⌚📱💻⌨️🖥️🖱️🕹️💾💿📷📸📹🎥📞☎️📺📻🎙️⏰⌛⏳📡🔋🔌💡🔦🕯️💸💵💰💳💎⚖️🧰🔧🔨⚒️🛠️⛏️🔩⚙️🧱⛓️🧲🔫💣🧨🪓🔪🗡️⚔️🛡️🔮🧿💈⚗️🔭🔬💊💉🧬🦠🧪🌡️🧹🧺🧻🚽🛁🔑🗝️🚪🛏️🧸🎁🎈🎏🎀🎊🎉✉️📦📜📄📊📈📉📅📌📍✂️🖊️✏️📝📚📖🔖🔒🔓') },
  { id: 'symbols', icon: '✅', list: split('✅☑️✔️❌❎➕➖➗✖️♾️‼️⁉️❓❔❕❗〰️💲⚠️🚸⛔🚫🔞📵🚭☢️☣️⬆️↗️➡️↘️⬇️↙️⬅️↖️↕️↔️🔄🔃🔀🔁🔂▶️⏩⏭️⏯️◀️⏪⏮️🔼⏫🔽⏬⏸️⏹️⏺️🎦🔅🔆📶📳📴🆗🆕🆙🆒🆓🆘🔟🔢#️⃣*️⃣0️⃣1️⃣2️⃣3️⃣4️⃣5️⃣6️⃣7️⃣8️⃣9️⃣🔴🟠🟡🟢🔵🟣⚫⚪🟤🔺🔻🔸🔹🔶🔷🔳🔲▪️▫️◾◽◼️◻️⬛⬜🟥🟧🟨🟩🟦🟪🏁🚩🎌🏴🏳️🏳️‍🌈🇹🇷') },
];

/** Son kullanılanlar yalnızca bu cihazda (localStorage) tutulur. */
export const RECENT_KEY = 'pl-emoji-recent';
export const RECENT_MAX = 24;

export function pushRecent(list: string[], e: string): string[] {
  return [e, ...list.filter((x) => x !== e)].slice(0, RECENT_MAX);
}
