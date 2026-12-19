"""Generates ../src/main/res/raw/watchface.xml (Watch Face Format v2).

Edit the layout here and run:  python3 watchface/tools/generate_watchface.py
"""
import os
FIVE, WEEK, DANGER, TRACK, TEXT, MUTED = "#FF6CBF8A", "#FFF29C4A", "#FFE5604D", "#FF3A3936", "#FFF2F0EA", "#FFA8A599"
W = 450
C = W // 2
START, SPAN = 6, 348
K = SPAN / 100  # degrees per percent
V = "[COMPLICATION.RANGED_VALUE_VALUE]"

def arc(d, color, thick, start, end, transforms="", cap="ROUND"):
    off = (W - d) / 2
    return f'''<Arc centerX="{C}" centerY="{C}" width="{d}" height="{d}" startAngle="{start}" endAngle="{end}">
            {transforms}<Stroke color="{color}" thickness="{thick}" cap="{cap}"/>
          </Arc>'''

def usage_slot(slot_id, d, base, src, text_box, align):
    # Fixed slot fed by our "usage" data source: track, used arc (base colour, red at 90%+), text.
    tx, ty, tw, th = text_box
    end = f'{START} + {V} * {K:.2f}'
    show_base = f'clamp(({V} - 0.2) * 1000, 0, 255) * clamp((89.5 - {V}) * 1000, 0, 255) / 255'
    show_red = f'clamp(({V} - 89.5) * 1000, 0, 255)'
    pace = f'{START} - [COMPLICATION.RANGED_VALUE_MIN] * {K:.2f}'
    text = lambda color, alpha: f'''<PartText x="{tx}" y="{ty}" width="{tw}" height="{th}" alpha="255">
          <Transform target="alpha" value="{alpha}"/>
          <Variant mode="AMBIENT" target="alpha" value="160"/>
          <Text align="{align}" ellipsis="TRUE">
            <Font family="SYNC_TO_DEVICE" size="22" weight="BOLD" color="{color}">
              <Template>%s<Parameter expression="[COMPLICATION.TEXT]"/></Template>
            </Font>
          </Text>
        </PartText>'''
    return f'''
    <ComplicationSlot slotId="{slot_id}" x="0" y="0" width="{W}" height="{W}" supportedTypes="RANGED_VALUE" isCustomizable="FALSE">
      <BoundingOval x="0" y="0" width="{W}" height="{W}"/>
      <DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="RANGED_VALUE" primaryProvider="app.usagemeter/app.usagemeter.wear.{src}" primaryProviderType="RANGED_VALUE"/>
      <Complication type="RANGED_VALUE">
        <PartDraw x="0" y="0" width="{W}" height="{W}">
          <Variant mode="AMBIENT" target="alpha" value="0"/>
          {arc(d, TRACK, 12, START, START + SPAN)}
        </PartDraw>
        <PartDraw x="0" y="0" width="{W}" height="{W}" alpha="255">
          <Transform target="alpha" value="{show_base}"/>
          {arc(d, base, 12, START, START + 0.1, f'<Transform target="endAngle" value="{end}"/>')}
        </PartDraw>
        <PartDraw x="0" y="0" width="{W}" height="{W}" alpha="0">
          <Transform target="alpha" value="{show_red}"/>
          {arc(d, DANGER, 12, START, START + 0.1, f'<Transform target="endAngle" value="{end}"/>')}
        </PartDraw>
        <PartDraw x="0" y="0" width="{W}" height="{W}" alpha="0">
          <Transform target="alpha" value="clamp(-[COMPLICATION.RANGED_VALUE_MIN] * 1000, 0, 255)"/>
          <Variant mode="AMBIENT" target="alpha" value="0"/>
          {arc(d, "#FFFFFFFF", 8, START, START + 0.2, f'<Transform target="startAngle" value="{pace}"/><Transform target="endAngle" value="{pace} + 0.2"/>')}
        </PartDraw>
        {text(base, f'255 - {show_red}')}
        {text(DANGER, show_red)}
      </Complication>
    </ComplicationSlot>'''

def pace_slot(slot_id, d, src):
    a = f'{START} + {V} * {K:.2f}'
    return f'''
    <ComplicationSlot slotId="{slot_id}" x="0" y="0" width="{W}" height="{W}" supportedTypes="RANGED_VALUE" isCustomizable="FALSE">
      <BoundingOval x="0" y="0" width="{W}" height="{W}"/>
      <DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="RANGED_VALUE" primaryProvider="app.usagemeter/app.usagemeter.wear.{src}" primaryProviderType="RANGED_VALUE"/>
      <Complication type="RANGED_VALUE">
        <PartDraw x="0" y="0" width="{W}" height="{W}">
          <Variant mode="AMBIENT" target="alpha" value="0"/>
          {arc(d, "#FFFFFFFF", 8, START, START + 0.2, f'<Transform target="startAngle" value="{a}"/><Transform target="endAngle" value="{a} + 0.2"/>')}
        </PartDraw>
      </Complication>
    </ComplicationSlot>'''

def font(size, color, bold=False, expr="[COMPLICATION.TEXT]"):
    w = ' weight="BOLD"' if bold else ''
    return f'<Font family="SYNC_TO_DEVICE" size="{size}"{w} color="{color}"><Template>%s<Parameter expression="{expr}"/></Template></Font>'

RV = f'clamp(({V} - [COMPLICATION.RANGED_VALUE_MIN]) / ([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN] + 0.0001), 0, 1)'
GP = 'clamp([COMPLICATION.GOAL_PROGRESS_VALUE] / ([COMPLICATION.GOAL_PROGRESS_TARGET_VALUE] + 0.0001), 0, 1)'
CIRCLE_TYPES = "SHORT_TEXT RANGED_VALUE GOAL_PROGRESS MONOCHROMATIC_IMAGE SMALL_IMAGE"

def ring_progress(s, fraction):
    m = s // 2
    return f"""<PartDraw x="0" y="0" width="{s}" height="{s}">
          <Arc centerX="{m}" centerY="{m}" width="{s - 8}" height="{s - 8}" startAngle="0" endAngle="360"><Stroke color="{TRACK}" thickness="5"/></Arc>
          <Arc centerX="{m}" centerY="{m}" width="{s - 8}" height="{s - 8}" startAngle="0" endAngle="0.1">
            <Transform target="endAngle" value="0.1 + {fraction} * 359.8"/>
            <Stroke color="{ACCENT}" thickness="5" cap="ROUND"/>
          </Arc>
        </PartDraw>"""

def circle_bg(s):
    return f'<PartDraw x="0" y="0" width="{s}" height="{s}"><Ellipse x="0" y="0" width="{s}" height="{s}"><Fill color="{CIRCLE}"/></Ellipse></PartDraw>'

def circle_slot(slot_id, name, x, y, s, provider, ptype):
    """Round complication like the ones on Samsung's info faces: filled circle, icon over value."""
    m = s // 2
    big = 24 if s >= 76 else 20
    return f"""
    <ComplicationSlot slotId="{slot_id}" displayName="@string/{name}" x="{x}" y="{y}" width="{s}" height="{s}" supportedTypes="{CIRCLE_TYPES}" isCustomizable="TRUE">
      <BoundingOval x="0" y="0" width="{s}" height="{s}"/>
      <DefaultProviderPolicy defaultSystemProvider="{provider}" defaultSystemProviderType="{ptype}"/>
      <Complication type="SHORT_TEXT">
        {circle_bg(s)}
        <PartImage x="{m - 13}" y="{int(s * 0.16)}" width="26" height="26" tintColor="{TEXT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
        <PartText x="3" y="{int(s * 0.50)}" width="{s - 6}" height="{big + 6}">
          <Text align="CENTER" ellipsis="TRUE">{font(big, TEXT, True)}</Text>
        </PartText>
      </Complication>
      <Complication type="RANGED_VALUE">
        {circle_bg(s)}
        {ring_progress(s, RV)}
        <PartImage x="{m - 10}" y="{int(s * 0.58)}" width="20" height="20" tintColor="{ACCENT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
        <PartText x="6" y="{int(s * 0.24)}" width="{s - 12}" height="{big + 8}">
          <Text align="CENTER" ellipsis="TRUE">{font(big + 2, TEXT, True)}</Text>
        </PartText>
      </Complication>
      <Complication type="GOAL_PROGRESS">
        {circle_bg(s)}
        {ring_progress(s, GP)}
        <PartImage x="{m - 10}" y="{int(s * 0.58)}" width="20" height="20" tintColor="{ACCENT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
        <PartText x="6" y="{int(s * 0.24)}" width="{s - 12}" height="{big + 8}">
          <Text align="CENTER" ellipsis="TRUE">{font(big, TEXT, True)}</Text>
        </PartText>
      </Complication>
      <Complication type="MONOCHROMATIC_IMAGE">
        {circle_bg(s)}
        <PartImage x="{m - 18}" y="{m - 18}" width="36" height="36" tintColor="{TEXT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
      </Complication>
      <Complication type="SMALL_IMAGE">
        {circle_bg(s)}
        <PartImage x="{int(s * 0.15)}" y="{int(s * 0.15)}" width="{int(s * 0.7)}" height="{int(s * 0.7)}">
          <Image resource="[COMPLICATION.SMALL_IMAGE]"/>
        </PartImage>
      </Complication>
    </ComplicationSlot>"""

def curved_slot(slot_id, name, start, end, box, provider, ptype, color):
    """Text that follows the circle just inside the usage rings (next event, media, sunrise)."""
    bx, by, bw, bh = box
    d = 350
    curved = lambda: f"""<PartText x="0" y="0" width="{W}" height="{W}">
          <TextCircular centerX="{C}" centerY="{C}" width="{d}" height="{d}" startAngle="{start}" endAngle="{end}" direction="CLOCKWISE" align="CENTER" ellipsis="TRUE">
            <Font family="SYNC_TO_DEVICE" size="19" weight="BOLD" color="{color}"><Template>%s %s<Parameter expression="[COMPLICATION.TITLE]"/><Parameter expression="[COMPLICATION.TEXT]"/></Template></Font>
          </TextCircular>
        </PartText>"""
    return f"""
    <ComplicationSlot slotId="{slot_id}" displayName="@string/{name}" x="0" y="0" width="{W}" height="{W}" supportedTypes="LONG_TEXT SHORT_TEXT" isCustomizable="TRUE">
      <BoundingBox x="{bx}" y="{by}" width="{bw}" height="{bh}"/>
      <DefaultProviderPolicy defaultSystemProvider="{provider}" defaultSystemProviderType="{ptype}"/>
      <Complication type="LONG_TEXT">
        {curved()}
      </Complication>
      <Complication type="SHORT_TEXT">
        {curved()}
      </Complication>
    </ComplicationSlot>"""

def wide_slot(slot_id, name, x, y, w, h, provider, ptype):
    """Wide panel under the clock (weather and the like): icon, then title and text on one line ("31°  Town")."""
    return f"""
    <ComplicationSlot slotId="{slot_id}" displayName="@string/{name}" x="{x}" y="{y}" width="{w}" height="{h}" supportedTypes="LONG_TEXT SHORT_TEXT RANGED_VALUE" isCustomizable="TRUE">
      <BoundingBox x="0" y="0" width="{w}" height="{h}"/>
      <DefaultProviderPolicy defaultSystemProvider="{provider}" defaultSystemProviderType="{ptype}"/>""" + "".join(f"""
      <Complication type="{t}">
        <PartImage x="8" y="{h // 2 - 17}" width="34" height="34">
          <Image resource="[COMPLICATION.SMALL_IMAGE]"/>
        </PartImage>
        <PartImage x="8" y="{h // 2 - 15}" width="30" height="30" tintColor="{ACCENT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
        <PartText x="48" y="{h // 2 - 16}" width="{w - 52}" height="32">
          <Text align="START" ellipsis="TRUE">
            <Font family="SYNC_TO_DEVICE" size="24" weight="BOLD" color="{TEXT}"><Template>%s  %s<Parameter expression="[COMPLICATION.TITLE]"/><Parameter expression="[COMPLICATION.TEXT]"/></Template></Font>
          </Text>
        </PartText>
      </Complication>""" for t in ("LONG_TEXT", "SHORT_TEXT", "RANGED_VALUE")) + """
    </ComplicationSlot>"""

ACCENT = "#FF4FC3F7"   # light blue, like the info-board face
CIRCLE = "#FF262626"
OUTER, INNER = 428, 400

def clock(fmt, alpha, ambient_alpha, y, h, size):
    return f"""<DigitalClock x="30" y="{y}" width="390" height="{h}" alpha="{alpha}">
      <Variant mode="AMBIENT" target="alpha" value="{ambient_alpha}"/>
      <TimeText format="{fmt}" hourFormat="SYNC_TO_DEVICE" align="CENTER" x="0" y="0" width="390" height="{h}">
        <Font family="SYNC_TO_DEVICE" size="{size}" color="{TEXT}"/>
      </TimeText>
    </DigitalClock>"""

xml = f"""<?xml version="1.0" encoding="utf-8"?>
<!--
  Claude usage watch face (Watch Face Format v2). Generated by watchface/tools/generate_watchface.py,
  450x450 canvas. Layout follows Samsung's "info board" style faces.
  Edge: outer ring = 5-hour usage (green), inner ring = weekly usage (orange); red at 90% or more;
  white dots = how much of each window has passed. Fixed slots 100-101 are fed by the
  Claude Usage watch app. Slots 0, 1, 3-6 are the user's choice (the runtime allows 8 slots in all) (long-press > Customise).
-->
<WatchFace width="{W}" height="{W}">
  <Metadata key="CLOCK_TYPE" value="DIGITAL"/>
  <Metadata key="PREVIEW_TIME" value="10:08:32"/>
  <Scene backgroundColor="#FF000000">
    {usage_slot(100, OUTER, FIVE, "FiveFaceSource", (40, 236, 178, 30), "END")}
    {usage_slot(101, INNER, WEEK, "WeekFaceSource", (232, 236, 178, 30), "START")}
    {curved_slot(0, "slot_arc_top_left", 244, 302, (20, 110, 95, 210), "NEXT_EVENT", "LONG_TEXT", ACCENT)}
    {curved_slot(1, "slot_arc_top_right", 54, 108, (335, 100, 95, 190), "EMPTY", "LONG_TEXT", ACCENT)}
    {circle_slot(3, "slot_top_left", 94, 62, 72, "EMPTY", "SHORT_TEXT")}
    {circle_slot(4, "slot_top", 183, 32, 84, "WATCH_BATTERY", "RANGED_VALUE")}
    {wide_slot(6, "slot_middle", 92, 272, 266, 60, "EMPTY", "LONG_TEXT")}
    {circle_slot(5, "slot_top_right", 284, 62, 72, "STEP_COUNT", "SHORT_TEXT")}
    <PartText x="125" y="126" width="200" height="30">
      <Text align="CENTER">
        <Font family="SYNC_TO_DEVICE" size="24" weight="BOLD" color="{ACCENT}">
          <Template>%s %s<Parameter expression="[DAY_OF_WEEK_S]"/><Parameter expression="[DAY]"/></Template>
        </Font>
      </Text>
    </PartText>
    {clock("hh:mm:ss", 255, 0, 150, 92, 78)}
    {clock("hh:mm", 0, 230, 150, 92, 78)}
  </Scene>
</WatchFace>
"""
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "res", "raw", "watchface.xml")
with open(out, "w") as f:
    f.write(xml)
print("wrote", os.path.normpath(out))
