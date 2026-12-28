// Convert Blockbench Minecraft Java exports to SC 0.7.1's on-soil quad format.
// Run with Node + pngjs 7: node tools/bake_sve_crops.js <art directory> [crop id ...]
// Source: <id>/textures/<id>.png and <id>/models/<id>_NN_<name>.json in phase order.
// Normal builds consume the baked resources and do not require Node or the art workspace.
'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { PNG } = require('pngjs');

const assets = path.resolve(__dirname, '../src/main/resources/assets/stardewcraftsve');
const prefix = 'stardewcraftsve:block/crop3d/';

// FaceBakery corner order, indexed by the high X/Y/Z bits of each cube corner.
const corners = {
    down: [1, 0, 4, 5], up: [2, 3, 7, 6], north: [6, 4, 0, 2],
    south: [3, 1, 5, 7], west: [2, 0, 1, 3], east: [7, 5, 4, 6]
};
const normals = {
    down: [0, -1, 0], up: [0, 1, 0], north: [0, 0, -1],
    south: [0, 0, 1], west: [-1, 0, 0], east: [1, 0, 0]
};
const sub = (a, b) => a.map((v, i) => v - b[i]);
const cross = ([x, y, z], [a, b, c]) => [y*c - z*b, z*a - x*c, x*b - y*a];
const dot = (a, b) => a.reduce((r, v, i) => r + v * b[i], 0);

function rotate(point, rotation, normal = false) {
    if (!rotation?.angle) return point;
    const axis = 'xyz'.indexOf(rotation.axis);
    assert(axis >= 0 && [-45, -22.5, 22.5, 45].includes(rotation.angle), 'Unsupported Java rotation');
    const u = (axis + 1) % 3, v = (axis + 2) % 3;
    const radians = Math.PI * rotation.angle / 180;
    const c = Math.cos(radians), s = Math.sin(radians);
    const origin = normal ? [0, 0, 0] : rotation.origin;
    const scale = rotation.rescale && !normal ? 1 / c : 1;
    const result = sub(point, origin);
    const x = result[u], y = result[v];
    result[u] = scale * (x*c - y*s);
    result[v] = scale * (x*s + y*c);
    return result.map((value, i) => value + origin[i]);
}

function quads(element) {
    const result = [];
    for (const [dir, face] of Object.entries(element.faces)) {
        if (!face.texture) continue;
        const [u, v, U, V] = face.uv;
        const uv = [[u, v], [u, V], [U, V], [U, v]];
        const turn = (face.rotation || 0) / 90;
        assert(Number.isInteger(turn) && turn >= 0 && turn <= 3);
        assert(face.uv.every(c => c >= 0 && c <= 16) && u !== U && v !== V, 'Invalid UV');
        const points = corners[dir].map((bits, k) => {
            const p = element.from.map((x, i) => bits & (4 >> i) ? element.to[i] : x);
            return [...rotate(p, element.rotation), ...uv[(k + turn) % 4].map(x => x / 16)]
                .map(value => +value.toFixed(7));
        });
        const n = cross(sub(points[1], points[0]), sub(points[2], points[0]));
        assert(dot(n, rotate(normals[dir], element.rotation, true)) > 1e-8, 'Inverted or empty ' + dir);
        result.push(points.flat());
    }
    return result;
}

function bounds(faces) {
    const from = [Infinity, Infinity, Infinity], to = [-Infinity, -Infinity, -Infinity];
    for (const q of faces) {
        assert(q.length === 20 && q.every(Number.isFinite));
        for (let i = 0; i < 20; i += 5) {
            for (let k = 0; k < 3; k++) {
                from[k] = Math.min(from[k], q[i + k]);
                to[k] = Math.max(to[k], q[i + k]);
            }
        }
    }
    assert(from.every(n => n >= -0.01) && to.every(n => n <= 16.01) && from[1] <= 0.45,
        'Single-block crop must fit and rest on the soil: ' + JSON.stringify({ from, to }));
    return { from, to };
}

// Use only painted texels referenced by the stage, never transparency or atlas padding.
function particle(atlas, faces) {
    const colors = [];
    for (const q of faces) {
        for (const [u, v] of [[0.25, 0.25], [0.75, 0.25], [0.75, 0.75], [0.25, 0.75]]) {
            const sample = k => q[k] + (q[k + 5] - q[k]) * u + (q[k + 15] - q[k]) * v;
            const i = 4 * (Math.floor(sample(3) * atlas.width) + Math.floor(sample(4) * atlas.height) * atlas.width);
            if (atlas.data[i + 3] >= 128) colors.push(i);
        }
    }
    assert(colors.length > 0, 'No painted UVs');
    const tile = new PNG({ width: 16, height: 16 });
    for (let i = 0; i < 256; i++) {
        const group = Math.floor(i / 32) * 8 + Math.floor(i % 16 / 2);
        const j = colors[((group * 197 + i % 2 + (i >> 4) % 2) * 31) % colors.length];
        atlas.data.copy(tile.data, i * 4, j, j + 4);
    }
    return PNG.sync.write(tile);
}

function bake(root, id) {
    assert(/^[a-z_]+$/.test(id));
    const source = path.join(root, id);
    const folder = path.join(source, 'models');
    const files = fs.readdirSync(folder).filter(f => f.startsWith(id + '_') && f.endsWith('.json')).sort();
    const phases = files.map((file, i) => {
        const name = file.slice(id.length + 1, -5);
        assert(name.startsWith(String(i).padStart(2, '0') + '_') && /^\d\d_[a-z_]+$/.test(name), file);
        return name;
    });
    const regrows = phases.at(-1)?.endsWith('_regrow');
    const mature = files.length - (regrows ? 2 : 1);
    assert(mature >= 3 && mature <= 6 && phases[mature].endsWith('_mature'), 'Incomplete growth sequence for ' + id);
    const output = new Map();
    const png = fs.readFileSync(path.join(source, 'textures', id + '.png'));
    const atlas = PNG.sync.read(png);
    assert(atlas.width === atlas.height && (atlas.width & (atlas.width - 1)) === 0);
    const texture = 'textures/block/crop3d/' + id;
    output.set(texture + '.png', png);
    const names = phases.map(name => prefix + id + '/phase_' + name);
    const models = files.map(file => {
        const model = JSON.parse(fs.readFileSync(path.join(folder, file), 'utf8').replace(/^\uFEFF/, ''));
        return model.elements.flatMap(quads);
    });
    const particles = { seed: 0, leaf: mature - 1, fruit: mature };
    for (const [type, i] of Object.entries(particles)) {
        output.set(texture + '_particle_' + type + '.png', particle(atlas, models[i]));
    }
    for (const [i, faces] of models.entries()) {
        const type = i === 0 ? 'seed' : i === mature ? 'fruit' : 'leaf';
        const model = {
            parent: 'minecraft:block/block',
            loader: 'stardewcraft:crop_geometry',
            render_type: 'minecraft:cutout',
            ambientocclusion: false,
            textures: { crop: prefix + id, particle: prefix + id + '_particle_' + type },
            quads: faces,
            'stardewcraft:collision': { mode: 'custom', boxes: [bounds(faces)] }
        };
        output.set('models/block/crop3d/' + id + '/phase_' + phases[i] + '.json', JSON.stringify(model) + '\n');
    }

    // potted changes the pose, not the stage. Stage zero is the legacy age fallback.
    const variants = {};
    for (let age = 0; age <= 3; age++) {
        for (let g = 0; g <= 8; g++) {
            let index = g === 0 ? age : Math.min(g - 1, mature);
            if (g === 8 && regrows) index = mature + 1;
            if (age === 0) index = 0;
            if (age === 3) index = mature;
            variants['age=' + age + ',growth_stage=' + g] = { model: names[index] };
        }
    }
    output.set('blockstates/' + id + '_crop.json', JSON.stringify({ variants }, null, 2) + '\n');
    for (const [name, data] of output) {
        const file = path.join(assets, name);
        fs.mkdirSync(path.dirname(file), { recursive: true });
        fs.writeFileSync(file, data);
    }
    console.log(id + ' · ' + files.length + ' stages · ' + models.map(m => m.length).join('/') + ' quads');
}

const [root, ...ids] = process.argv.slice(2);
assert(root, 'Provide the art directory containing the crop subdirectories');
if (!ids.length) {
    for (const name of fs.readdirSync(path.join(assets, 'blockstates')).sort()) {
        if (name.endsWith('_crop.json')) ids.push(name.slice(0, -10));
    }
}
for (const id of ids) bake(root, id);
