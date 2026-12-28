--[[
	Galaxy Runner — Pass 2a: WORLD ONLY
	===================================
	Paste this whole file into Roblox Studio's Command Bar (View > Command Bar)
	in an empty Baseplate place, press Enter, then File > Save.

	Safe to run again: it deletes what it built last time and rebuilds it.
	It does NOT add gameplay. Running, coins, eggs and UI come in pass 2b.

	What it builds:
	  Workspace.GalaxyRunner
	    Hub          spawn platform, SpawnLocation, egg pedestal, sell ring, start gate
	    Track        3-lane track, 10 segments (Segment_01 … Segment_10)
	    Background   Planets, Asteroids (low-poly, no collision)
	  ServerStorage.GalaxyRunnerTemplates.TrackSegment   copy used by pass 2b to spawn track
	  ReplicatedStorage.GalaxyRunnerShared.WorldConfig  lane/segment numbers shared by scripts
	  Lighting: GR_Sky, GR_Atmosphere, GR_Bloom, GR_ColorCorrection
]]

local Workspace = game:GetService("Workspace")
local Lighting = game:GetService("Lighting")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local ServerStorage = game:GetService("ServerStorage")

----------------------------------------------------------------------------
-- Numbers shared with gameplay (also written to WorldConfig below)
----------------------------------------------------------------------------
local LANE_WIDTH = 8
local LANE_X = { -LANE_WIDTH, 0, LANE_WIDTH } -- Left, Center, Right
local LANE_NAMES = { "Left", "Center", "Right" }
local SEGMENT_LENGTH = 64
local START_SEGMENTS = 10
local TRACK_START_Z = -30 -- the track runs from here toward -Z
local TRACK_HALF_WIDTH = LANE_WIDTH * 1.5 -- 12 studs: outer edge of outer lanes
local HUB_RADIUS = 35

----------------------------------------------------------------------------
-- Palette (bright low-poly space, matched to Evan's orange/blue and Wobi)
----------------------------------------------------------------------------
local C = {
	LaneA = Color3.fromRGB(92, 110, 235), -- blue lane
	LaneB = Color3.fromRGB(120, 96, 230), -- violet lane (alternates)
	Divider = Color3.fromRGB(80, 235, 255), -- neon cyan
	Rail = Color3.fromRGB(255, 128, 32), -- Evan orange
	Under = Color3.fromRGB(40, 40, 110),
	Hub = Color3.fromRGB(70, 82, 200),
	HubTrim = Color3.fromRGB(255, 200, 40), -- star gold
	Egg = Color3.fromRGB(110, 220, 255), -- Wobi blue
	EggSpot = Color3.fromRGB(120, 230, 90), -- antenna green
	Pedestal = Color3.fromRGB(255, 128, 32),
	Sell = Color3.fromRGB(90, 255, 140),
	Gate = Color3.fromRGB(40, 60, 190),
	White = Color3.fromRGB(255, 255, 255),
	Rock = { Color3.fromRGB(120, 108, 140), Color3.fromRGB(150, 120, 110), Color3.fromRGB(96, 92, 120) },
}

----------------------------------------------------------------------------
-- Helpers
----------------------------------------------------------------------------
local function clear(parent: Instance, name: string)
	local old = parent:FindFirstChild(name)
	while old do
		old:Destroy()
		old = parent:FindFirstChild(name)
	end
end

local function folder(name: string, parent: Instance): Folder
	local f = Instance.new("Folder")
	f.Name = name
	f.Parent = parent
	return f
end

local function model(name: string, parent: Instance): Model
	local m = Instance.new("Model")
	m.Name = name
	m.Parent = parent
	return m
end

-- part{ Name, Size, CFrame, Color, Material, Shape, Parent, CanCollide, Transparency, ... }
local function part(props): Part
	local p = Instance.new("Part")
	p.Anchored = true
	p.TopSurface = Enum.SurfaceType.Smooth
	p.BottomSurface = Enum.SurfaceType.Smooth
	p.Material = Enum.Material.SmoothPlastic
	local parent = props.Parent
	props.Parent = nil
	for k, v in props do
		(p :: any)[k] = v
	end
	p.Parent = parent
	return p
end

-- Flat cylinder (disc) lying on the ground. Cylinder axis is X, so roll it 90°.
local function disc(name: string, diameter: number, height: number, center: Vector3, color: Color3, parent: Instance)
	return part({
		Name = name,
		Shape = Enum.PartType.Cylinder,
		Size = Vector3.new(height, diameter, diameter),
		CFrame = CFrame.new(center) * CFrame.Angles(0, 0, math.rad(90)),
		Color = color,
		Parent = parent,
	})
end

-- A ring made of flat blocks (Roblox has no torus primitive).
local function ring(name: string, center: CFrame, radius: number, segments: number, thickness: number, color: Color3, material, parent: Instance): Model
	local m = model(name, parent)
	local arc = 2 * math.pi * radius / segments
	for i = 1, segments do
		local a = (i / segments) * 2 * math.pi
		part({
			Name = string.format("RingPiece_%02d", i),
			Size = Vector3.new(thickness, thickness * 0.5, arc * 1.08),
			CFrame = center * CFrame.Angles(0, a, 0) * CFrame.new(radius, 0, 0),
			Color = color,
			Material = material,
			CanCollide = false,
			CastShadow = false,
			Parent = m,
		})
	end
	return m
end

local function billboard(text: string, color: Color3, adornee: BasePart, offsetY: number, name: string)
	local gui = Instance.new("BillboardGui")
	gui.Name = name
	gui.Size = UDim2.fromScale(10, 2.5)
	gui.StudsOffset = Vector3.new(0, offsetY, 0)
	gui.AlwaysOnTop = false
	gui.LightInfluence = 0
	gui.MaxDistance = 120
	local label = Instance.new("TextLabel")
	label.Name = "Label"
	label.Size = UDim2.fromScale(1, 1)
	label.BackgroundTransparency = 1
	label.Font = Enum.Font.FredokaOne
	label.TextScaled = true
	label.Text = text
	label.TextColor3 = color
	label.TextStrokeTransparency = 0
	label.TextStrokeColor3 = Color3.fromRGB(20, 20, 60)
	label.Parent = gui
	gui.Adornee = adornee
	gui.Parent = adornee
	return gui
end

----------------------------------------------------------------------------
-- 0. Clean previous build
----------------------------------------------------------------------------
clear(Workspace, "GalaxyRunner")
clear(ServerStorage, "GalaxyRunnerTemplates")
clear(ReplicatedStorage, "GalaxyRunnerShared")
for _, n in { "GR_Sky", "GR_Atmosphere", "GR_Bloom", "GR_ColorCorrection" } do
	clear(Lighting, n)
end
-- The default Baseplate would show under the floating track: remove it.
local baseplate = Workspace:FindFirstChild("Baseplate")
if baseplate then
	baseplate:Destroy()
end
local defaultSpawn = Workspace:FindFirstChild("SpawnLocation")
if defaultSpawn then
	defaultSpawn:Destroy()
end

local root = folder("GalaxyRunner", Workspace)
local hubF = folder("Hub", root)
local trackF = folder("Track", root)
local bgF = folder("Background", root)
local planetsF = folder("Planets", bgF)
local asteroidsF = folder("Asteroids", bgF)

----------------------------------------------------------------------------
-- 1. Lighting: night sky full of stars, but bright, saturated colors
----------------------------------------------------------------------------
Lighting.ClockTime = 0
Lighting.Brightness = 2
Lighting.Ambient = Color3.fromRGB(150, 140, 200)
Lighting.OutdoorAmbient = Color3.fromRGB(170, 160, 230)
Lighting.EnvironmentDiffuseScale = 0.6
Lighting.EnvironmentSpecularScale = 0.4
Lighting.GlobalShadows = true

local sky = Instance.new("Sky")
sky.Name = "GR_Sky"
sky.StarCount = 5000
sky.CelestialBodiesShown = false
sky.Parent = Lighting

local atmosphere = Instance.new("Atmosphere")
atmosphere.Name = "GR_Atmosphere"
atmosphere.Density = 0.25
atmosphere.Offset = 0.1
atmosphere.Color = Color3.fromRGB(120, 90, 220)
atmosphere.Decay = Color3.fromRGB(40, 30, 120)
atmosphere.Glare = 0
atmosphere.Haze = 1
atmosphere.Parent = Lighting

local bloom = Instance.new("BloomEffect")
bloom.Name = "GR_Bloom"
bloom.Intensity = 0.6
bloom.Size = 30
bloom.Threshold = 1.6
bloom.Parent = Lighting

local cc = Instance.new("ColorCorrectionEffect")
cc.Name = "GR_ColorCorrection"
cc.Saturation = 0.2
cc.Contrast = 0.08
cc.Brightness = 0.03
cc.Parent = Lighting

----------------------------------------------------------------------------
-- 2. Hub: spawn platform, spawn, egg pedestal, sell ring, start gate
----------------------------------------------------------------------------
local platform = disc("SpawnPlatform", HUB_RADIUS * 2, 2, Vector3.new(0, -1, 0), C.Hub, hubF)
platform.Material = Enum.Material.SmoothPlastic
ring("PlatformTrim", CFrame.new(0, 0.1, 0), HUB_RADIUS - 0.6, 48, 1.2, C.HubTrim, Enum.Material.Neon, hubF)
local underGlow = disc("PlatformUnderGlow", HUB_RADIUS * 1.6, 1, Vector3.new(0, -2.6, 0), C.Divider, hubF)
underGlow.Material = Enum.Material.Neon
underGlow.CanCollide = false

local spawn = Instance.new("SpawnLocation")
spawn.Name = "SpawnLocation"
spawn.Anchored = true
spawn.Neutral = true
spawn.Duration = 0 -- no force field bubble
spawn.Size = Vector3.new(8, 1, 8)
spawn.CFrame = CFrame.new(0, 0.5, 20)
spawn.Color = C.HubTrim
spawn.Material = Enum.Material.Neon
spawn.TopSurface = Enum.SurfaceType.Smooth
spawn.Parent = hubF
local spawnDecal = spawn:FindFirstChildOfClass("Decal")
if spawnDecal then
	spawnDecal:Destroy()
end

-- Egg pedestal (left side of the hub)
local eggModel = model("EggPedestal", hubF)
local EGG_POS = Vector3.new(-20, 0, 2)
disc("Base", 12, 1, EGG_POS + Vector3.new(0, 0.5, 0), C.Pedestal, eggModel)
local column = disc("Column", 7, 3, EGG_POS + Vector3.new(0, 2.5, 0), C.Gate, eggModel)
column.Material = Enum.Material.SmoothPlastic
local glow = disc("TopGlow", 7.6, 0.4, EGG_POS + Vector3.new(0, 4.2, 0), C.Divider, eggModel)
glow.Material = Enum.Material.Neon
local egg = part({
	Name = "Egg",
	Shape = Enum.PartType.Ball,
	Size = Vector3.new(5, 5, 5),
	CFrame = CFrame.new(EGG_POS + Vector3.new(0, 7.6, 0)),
	Color = C.Egg,
	Parent = eggModel,
})
local eggMesh = Instance.new("SpecialMesh")
eggMesh.Name = "EggShape"
eggMesh.MeshType = Enum.MeshType.Sphere
eggMesh.Scale = Vector3.new(1, 1.3, 1) -- taller than wide: egg shape
eggMesh.Parent = egg
for i = 1, 5 do -- green spots
	local a = i * 2 * math.pi / 5
	part({
		Name = string.format("Spot_%d", i),
		Shape = Enum.PartType.Ball,
		Size = Vector3.new(1.2, 1.2, 1.2),
		CFrame = CFrame.new(EGG_POS + Vector3.new(math.cos(a) * 2.25, 7.6 + (i % 2) * 1.2 - 0.4, math.sin(a) * 2.25)),
		Color = C.EggSpot,
		CanCollide = false,
		Parent = eggModel,
	})
end
local eggLight = Instance.new("PointLight")
eggLight.Name = "EggLight"
eggLight.Color = C.Egg
eggLight.Range = 14
eggLight.Brightness = 2
eggLight.Parent = egg
billboard("WOBI EGG", C.White, egg, 5, "EggSign")
eggModel.PrimaryPart = egg
eggModel:SetAttribute("EggId", "Basic")

-- Sell ring (right side of the hub)
local sellModel = model("SellRing", hubF)
local SELL_POS = Vector3.new(20, 0, 2)
ring("Ring", CFrame.new(SELL_POS + Vector3.new(0, 0.3, 0)), 6, 24, 1, C.Sell, Enum.Material.Neon, sellModel)
local sellZone = disc("SellZone", 11, 0.2, SELL_POS + Vector3.new(0, 0.1, 0), C.Sell, sellModel)
sellZone.Material = Enum.Material.Neon
sellZone.Transparency = 0.55
sellZone.CanCollide = false
sellZone.CanQuery = true
sellZone.CanTouch = true
local sellPost = part({
	Name = "SignPost",
	Size = Vector3.new(0.8, 6, 0.8),
	CFrame = CFrame.new(SELL_POS + Vector3.new(0, 3, -7)),
	Color = C.Gate,
	Parent = sellModel,
})
billboard("SELL", C.Sell, sellPost, 4.5, "SellSign")
sellModel.PrimaryPart = sellZone

-- Start gate where the hub meets the track
local gate = model("StartGate", hubF)
local GATE_Z = TRACK_START_Z + 2
for _, side in { -1, 1 } do
	part({
		Name = side < 0 and "PillarLeft" or "PillarRight",
		Size = Vector3.new(3, 16, 3),
		CFrame = CFrame.new(side * (TRACK_HALF_WIDTH + 2.5), 8, GATE_Z),
		Color = C.Gate,
		Parent = gate,
	})
	part({
		Name = side < 0 and "PillarLightLeft" or "PillarLightRight",
		Size = Vector3.new(3.2, 1, 3.2),
		CFrame = CFrame.new(side * (TRACK_HALF_WIDTH + 2.5), 12, GATE_Z),
		Color = C.Rail,
		Material = Enum.Material.Neon,
		CanCollide = false,
		Parent = gate,
	})
end
local arch = part({
	Name = "Arch",
	Size = Vector3.new(TRACK_HALF_WIDTH * 2 + 8, 4, 3),
	CFrame = CFrame.new(0, 18, GATE_Z),
	Color = C.Gate,
	Parent = gate,
})
local signGui = Instance.new("SurfaceGui")
signGui.Name = "TitleSign"
signGui.Face = Enum.NormalId.Back -- faces the hub (+Z)
signGui.LightInfluence = 0
signGui.PixelsPerStud = 40
signGui.Parent = arch
local title = Instance.new("TextLabel")
title.Name = "Title"
title.Size = UDim2.fromScale(1, 1)
title.BackgroundTransparency = 1
title.Font = Enum.Font.FredokaOne
title.TextScaled = true
title.Text = "GALAXY RUNNER"
title.TextColor3 = C.HubTrim
title.TextStrokeTransparency = 0
title.TextStrokeColor3 = Color3.fromRGB(20, 20, 60)
title.Parent = signGui

local startLine = part({
	Name = "RunStartLine",
	Size = Vector3.new(TRACK_HALF_WIDTH * 2, 0.1, 1.5),
	CFrame = CFrame.new(0, 0.06, TRACK_START_Z - 1),
	Color = C.HubTrim,
	Material = Enum.Material.Neon,
	CanCollide = false,
	CanTouch = true,
	Parent = gate,
})
startLine:SetAttribute("Role", "RunStart")

----------------------------------------------------------------------------
-- 3. Track: one segment template, copied START_SEGMENTS times
----------------------------------------------------------------------------
-- Built around z = 0 and moved into place. Top of the lanes is at y = 0.
local function buildSegment(colorIndex: number): Model
	local seg = Instance.new("Model")
	seg.Name = "TrackSegment"
	local L = SEGMENT_LENGTH
	for i, x in LANE_X do
		local c = ((i + colorIndex) % 2 == 0) and C.LaneA or C.LaneB
		part({
			Name = "Lane_" .. LANE_NAMES[i],
			Size = Vector3.new(LANE_WIDTH, 2, L),
			CFrame = CFrame.new(x, -1, 0),
			Color = c,
			Parent = seg,
		})
	end
	for i, x in { -LANE_WIDTH / 2, LANE_WIDTH / 2 } do
		part({
			Name = i == 1 and "Divider_LeftCenter" or "Divider_CenterRight",
			Size = Vector3.new(0.4, 0.1, L),
			CFrame = CFrame.new(x, 0.05, 0),
			Color = C.Divider,
			Material = Enum.Material.Neon,
			CanCollide = false,
			CastShadow = false,
			Parent = seg,
		})
	end
	for _, side in { -1, 1 } do
		part({
			Name = side < 0 and "Rail_Left" or "Rail_Right",
			Size = Vector3.new(1, 1.5, L),
			CFrame = CFrame.new(side * (TRACK_HALF_WIDTH + 0.5), 0.75, 0),
			Color = C.Rail,
			Material = Enum.Material.Neon,
			Parent = seg,
		})
		-- Invisible wall so nobody falls off the side; lane logic in 2b keeps Evan inside anyway.
		part({
			Name = side < 0 and "SideWall_Left" or "SideWall_Right",
			Size = Vector3.new(1, 12, L),
			CFrame = CFrame.new(side * (TRACK_HALF_WIDTH + 0.5), 6, 0),
			Transparency = 1,
			CastShadow = false,
			Parent = seg,
		})
	end
	part({
		Name = "Underside",
		Size = Vector3.new(TRACK_HALF_WIDTH * 2 - 4, 1.5, L - 2),
		CFrame = CFrame.new(0, -2.6, 0),
		Color = C.Under,
		CanCollide = false,
		Parent = seg,
	})
	part({
		Name = "UnderGlow",
		Size = Vector3.new(TRACK_HALF_WIDTH * 2 - 8, 0.4, L - 4),
		CFrame = CFrame.new(0, -3.5, 0),
		Color = C.Divider,
		Material = Enum.Material.Neon,
		CanCollide = false,
		CastShadow = false,
		Parent = seg,
	})
	-- Empty folders that pass 2b fills with obstacles and Star Coins.
	folder("Obstacles", seg)
	folder("Coins", seg)
	seg.PrimaryPart = seg:FindFirstChild("Lane_Center") :: BasePart
	return seg
end

local function moveModel(m: Model, offset: Vector3)
	for _, d in m:GetDescendants() do
		if d:IsA("BasePart") then
			d.CFrame = d.CFrame + offset
		end
	end
end

local templates = folder("GalaxyRunnerTemplates", ServerStorage)
local template = buildSegment(0)
template.Parent = templates

for i = 1, START_SEGMENTS do
	local seg = buildSegment(i)
	seg.Name = string.format("Segment_%02d", i)
	seg:SetAttribute("SegmentIndex", i)
	moveModel(seg, Vector3.new(0, 0, TRACK_START_Z - SEGMENT_LENGTH * (i - 0.5)))
	seg.Parent = trackF
end

----------------------------------------------------------------------------
-- 4. Background: planets and low-poly asteroids (no collision, no shadows)
----------------------------------------------------------------------------
-- Pass 2b moves the whole Background folder along with the runner so it never ends.
local function planet(name: string, pos: Vector3, size: number, color: Color3, material)
	local m = model(name, planetsF)
	local body = part({
		Name = "Body",
		Shape = Enum.PartType.Ball,
		Size = Vector3.new(size, size, size),
		CFrame = CFrame.new(pos),
		Color = color,
		Material = material or Enum.Material.SmoothPlastic,
		CanCollide = false,
		CanQuery = false,
		CanTouch = false,
		CastShadow = false,
		Parent = m,
	})
	m.PrimaryPart = body
	return m, body
end

planet("Planet_Violet", Vector3.new(-260, 90, -420), 150, Color3.fromRGB(150, 90, 230))
planet("Planet_Earthy", Vector3.new(300, 140, -650), 210, Color3.fromRGB(60, 150, 235))
planet("Planet_Lava", Vector3.new(-380, -40, -900), 120, Color3.fromRGB(255, 110, 50))
planet("Planet_Mint", Vector3.new(220, -70, -260), 70, Color3.fromRGB(110, 230, 170))
planet("Planet_Pink", Vector3.new(-150, 200, -1200), 90, Color3.fromRGB(255, 120, 200))
planet("Moon_Gold", Vector3.new(140, 60, -150), 26, C.HubTrim, Enum.Material.Neon)

local ringed, ringedBody = planet("Planet_Ringed", Vector3.new(380, 30, -1100), 170, Color3.fromRGB(255, 190, 90))
ring("Rings", ringedBody.CFrame * CFrame.Angles(math.rad(18), 0, math.rad(-12)), 150, 40, 14,
	Color3.fromRGB(255, 225, 160), Enum.Material.SmoothPlastic, ringed)

-- Continents on the earthy planet, low-poly blobs
local earthy = planetsF:FindFirstChild("Planet_Earthy") :: Model
for i, offset in { Vector3.new(-60, 50, 70), Vector3.new(40, -30, 90), Vector3.new(-20, 80, -40) } do
	part({
		Name = "Continent_" .. i,
		Shape = Enum.PartType.Ball,
		Size = Vector3.new(80, 80, 80),
		-- 85 studs from the center of a 105-radius planet: the blob pokes out as a continent
		CFrame = CFrame.new(Vector3.new(300, 140, -650) + offset.Unit * 85),
		Color = Color3.fromRGB(110, 210, 90),
		CanCollide = false,
		CanQuery = false,
		CanTouch = false,
		CastShadow = false,
		Parent = earthy,
	})
end

-- Asteroids: 3 rotated blocks each, deterministic layout (seed 42)
local rng = Random.new(42)
local ASTEROID_COUNT = 60
for i = 1, ASTEROID_COUNT do
	local side = (i % 2 == 0) and 1 or -1
	local center = Vector3.new(
		side * rng:NextNumber(45, 220),
		rng:NextNumber(-60, 90),
		rng:NextNumber(-1100, 80)
	)
	local scale = rng:NextNumber(3, 14)
	local color = C.Rock[rng:NextInteger(1, #C.Rock)]
	local m = model(string.format("Asteroid_%02d", i), asteroidsF)
	for j = 1, 3 do
		local p = part({
			Name = "Chunk_" .. j,
			Size = Vector3.new(
				scale * rng:NextNumber(0.7, 1.3),
				scale * rng:NextNumber(0.6, 1.1),
				scale * rng:NextNumber(0.7, 1.3)
			),
			CFrame = CFrame.new(center + Vector3.new(
				rng:NextNumber(-0.3, 0.3) * scale,
				rng:NextNumber(-0.3, 0.3) * scale,
				rng:NextNumber(-0.3, 0.3) * scale
			)) * CFrame.Angles(
				rng:NextNumber(0, math.pi),
				rng:NextNumber(0, math.pi),
				rng:NextNumber(0, math.pi)
			),
			Color = color,
			CanCollide = false,
			CanQuery = false,
			CanTouch = false,
			CastShadow = false,
			Parent = m,
		})
		if j == 1 then
			m.PrimaryPart = p
		end
	end
end

----------------------------------------------------------------------------
-- 5. Shared config for later scripts
----------------------------------------------------------------------------
local shared = folder("GalaxyRunnerShared", ReplicatedStorage)
local cfg = Instance.new("ModuleScript")
cfg.Name = "WorldConfig"
cfg.Source = string.format(
	[==[-- Generated by 01_build_world.luau. Rerun that script to change these.
return {
	LANE_WIDTH = %d,
	LANE_X = { %d, 0, %d }, -- Left, Center, Right
	SEGMENT_LENGTH = %d,
	START_SEGMENTS = %d,
	TRACK_START_Z = %d,
	TRACK_HALF_WIDTH = %d,
	HUB_RADIUS = %d,
}
]==],
	LANE_WIDTH, -LANE_WIDTH, LANE_WIDTH, SEGMENT_LENGTH, START_SEGMENTS, TRACK_START_Z, TRACK_HALF_WIDTH, HUB_RADIUS
)
cfg.Parent = shared

----------------------------------------------------------------------------
-- Report
----------------------------------------------------------------------------
local count = 0
for _, d in root:GetDescendants() do
	if d:IsA("BasePart") then
		count += 1
	end
end
print(string.format("[Galaxy Runner] World built: %d parts, %d track segments, %d asteroids. Save the place now.",
	count, #trackF:GetChildren(), #asteroidsF:GetChildren()))
