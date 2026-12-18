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
    text = lambda color, alpha: f'''<PartText x="{tx}" y="{ty}" width="{tw}" height="{th}" alpha="255">
          <Transform target="alpha" value="{alpha}"/>
          <Variant mode="AMBIENT" target="alpha" value="160"/>
          <Text align="{align}" ellipsis="TRUE">
            <Font family="SYNC_TO_DEVICE" size="25" weight="BOLD" color="{color}">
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
          {arc(d, TRACK, 15, START, START + SPAN)}
        </PartDraw>
        <PartDraw x="0" y="0" width="{W}" height="{W}" alpha="255">
          <Transform target="alpha" value="{show_base}"/>
          {arc(d, base, 15, START, START + 0.1, f'<Transform target="endAngle" value="{end}"/>')}
        </PartDraw>
        <PartDraw x="0" y="0" width="{W}" height="{W}" alpha="0">
          <Transform target="alpha" value="{show_red}"/>
          {arc(d, DANGER, 15, START, START + 0.1, f'<Transform target="endAngle" value="{end}"/>')}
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
          {arc(d, "#FFFFFFFF", 10, START, START + 0.2, f'<Transform target="startAngle" value="{a}"/><Transform target="endAngle" value="{a} + 0.2"/>')}
        </PartDraw>
      </Complication>
    </ComplicationSlot>'''

def font(size, color, bold=False, expr="[COMPLICATION.TEXT]"):
    w = ' weight="BOLD"' if bold else ''
    return f'<Font family="SYNC_TO_DEVICE" size="{size}"{w} color="{color}"><Template>%s<Parameter expression="{expr}"/></Template></Font>'

def user_slot(slot_id, name, x, y, s, sys_provider, sys_type):
    m = s // 2
    rv = f'clamp(({V} - [COMPLICATION.RANGED_VALUE_MIN]) / ([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN] + 0.0001), 0, 1)'
    return f'''
    <ComplicationSlot slotId="{slot_id}" displayName="@string/{name}" x="{x}" y="{y}" width="{s}" height="{s}" supportedTypes="SHORT_TEXT RANGED_VALUE MONOCHROMATIC_IMAGE SMALL_IMAGE" isCustomizable="TRUE">
      <BoundingOval x="0" y="0" width="{s}" height="{s}"/>
      <DefaultProviderPolicy defaultSystemProvider="{sys_provider}" defaultSystemProviderType="{sys_type}"/>
      <Complication type="SHORT_TEXT">
        <PartDraw x="0" y="0" width="{s}" height="{s}">
          <Ellipse x="1" y="1" width="{s - 2}" height="{s - 2}"><Stroke color="{TRACK}" thickness="2"/></Ellipse>
        </PartDraw>
        <PartImage x="{m - 11}" y="9" width="22" height="22" tintColor="{TEXT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
        <PartText x="3" y="{m - 2}" width="{s - 6}" height="22">
          <Text align="CENTER" ellipsis="TRUE">{font(15, TEXT, True)}</Text>
        </PartText>
        <PartText x="8" y="{m + 18}" width="{s - 16}" height="16">
          <Text align="CENTER" ellipsis="TRUE">{font(13, MUTED, False, "[COMPLICATION.TITLE]")}</Text>
        </PartText>
      </Complication>
      <Complication type="RANGED_VALUE">
        <PartDraw x="0" y="0" width="{s}" height="{s}">
          <Arc centerX="{m}" centerY="{m}" width="{s - 6}" height="{s - 6}" startAngle="0" endAngle="360"><Stroke color="{TRACK}" thickness="4"/></Arc>
          <Arc centerX="{m}" centerY="{m}" width="{s - 6}" height="{s - 6}" startAngle="0" endAngle="0.1">
            <Transform target="endAngle" value="0.1 + {rv} * 359.8"/>
            <Stroke color="{TEXT}" thickness="4" cap="ROUND"/>
          </Arc>
        </PartDraw>
        <PartImage x="{m - 10}" y="12" width="20" height="20" tintColor="{TEXT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
        <PartText x="6" y="{m}" width="{s - 12}" height="22">
          <Text align="CENTER" ellipsis="TRUE">{font(18, TEXT, True)}</Text>
        </PartText>
      </Complication>
      <Complication type="MONOCHROMATIC_IMAGE">
        <PartDraw x="0" y="0" width="{s}" height="{s}">
          <Ellipse x="1" y="1" width="{s - 2}" height="{s - 2}"><Stroke color="{TRACK}" thickness="2"/></Ellipse>
        </PartDraw>
        <PartImage x="{m - 18}" y="{m - 18}" width="36" height="36" tintColor="{TEXT}">
          <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]"/>
        </PartImage>
      </Complication>
      <Complication type="SMALL_IMAGE">
        <PartImage x="4" y="4" width="{s - 8}" height="{s - 8}">
          <Image resource="[COMPLICATION.SMALL_IMAGE]"/>
        </PartImage>
      </Complication>
    </ComplicationSlot>'''

OUTER, INNER = 422, 382
xml = f'''<?xml version="1.0" encoding="utf-8"?>
<!--
  Claude usage watch face (Watch Face Format v2). Generated layout, 450x450 canvas.
  Outer ring: 5-hour usage (green), inner ring: weekly usage (orange); red at 90% or more.
  White dots: how much of each window has passed. Fixed slots 100-103 are fed by the
  Claude Usage watch app's complication data sources; slots 0-3 are the user's choice.
-->
<WatchFace width="{W}" height="{W}">
  <Metadata key="CLOCK_TYPE" value="DIGITAL"/>
  <Metadata key="PREVIEW_TIME" value="10:08:32"/>
  <Scene backgroundColor="#FF000000">
    {usage_slot(100, OUTER, FIVE, "FiveUsageSource", (18, 228, 200, 34), "END")}
    {usage_slot(101, INNER, WEEK, "WeekUsageSource", (232, 228, 200, 34), "START")}
    {pace_slot(102, OUTER, "FivePaceSource")}
    {pace_slot(103, INNER, "WeekPaceSource")}
    <DigitalClock x="45" y="118" width="360" height="116">
      <Variant mode="AMBIENT" target="alpha" value="200"/>
      <TimeText format="hh:mm" hourFormat="SYNC_TO_DEVICE" align="CENTER" x="0" y="0" width="360" height="116">
        <Font family="SYNC_TO_DEVICE" size="90" weight="BOLD" color="{TEXT}"/>
      </TimeText>
    </DigitalClock>
    {user_slot(0, "slot_top", 189, 48, 72, "DAY_OF_WEEK", "SHORT_TEXT")}
    {user_slot(1, "slot_left", 108, 286, 72, "WATCH_BATTERY", "RANGED_VALUE")}
    {user_slot(2, "slot_bottom", 189, 318, 72, "STEP_COUNT", "SHORT_TEXT")}
    {user_slot(3, "slot_right", 270, 286, 72, "NEXT_EVENT", "SHORT_TEXT")}
  </Scene>
</WatchFace>
'''
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "res", "raw", "watchface.xml")
with open(out, "w") as f:
    f.write(xml)
print("wrote", os.path.normpath(out))
