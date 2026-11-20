export const compositeDemo = {
  id: 'chem-composite-iron-001',
  subject: '化学',
  title: '铁及其化合物综合探究',
  difficulty: '中等',
  concept: '铁、亚铁盐与氧化还原反应',
  material: '取少量铁粉加入足量稀盐酸，观察到有气泡产生，充分反应后得到浅绿色溶液。向反应后的溶液中滴加新制氯水，溶液颜色发生变化。请结合反应过程完成下列问题。',
  questions: [
    {
      id: 'iron-q1',
      title: '铁粉与稀盐酸反应时，产生的气体是什么？',
      answer: '氢气（H₂）',
      accepted: ['氢气', 'H2', 'H₂'],
      hints: ['先回忆活泼金属与稀盐酸反应的共同产物。', '铁置换的是盐酸中的氢元素。'],
      quickSolution: '铁比氢活泼，能从稀盐酸中置换出氢气，因此气体是氢气。',
      referenceAnswer: '产生的气体是氢气（H₂）。'
    },
    {
      id: 'iron-q2',
      title: '反应后浅绿色溶液中的主要溶质是什么？',
      answer: '氯化亚铁（FeCl₂）',
      accepted: ['氯化亚铁', 'FeCl2', 'FeCl₂'],
      hints: ['铁与稀盐酸反应通常生成亚铁盐。', '浅绿色是溶液中 Fe²⁺ 的典型颜色。'],
      quickSolution: '铁与盐酸生成氯化亚铁和氢气，浅绿色对应 Fe²⁺，所以主要溶质是氯化亚铁。',
      referenceAnswer: '主要溶质是氯化亚铁（FeCl₂）。'
    },
    {
      id: 'iron-q3',
      title: '写出铁与稀盐酸反应的离子方程式。',
      answer: 'Fe + 2H⁺ = Fe²⁺ + H₂↑',
      accepted: ['Fe+2H+=Fe2++H2', 'Fe+2H⁺=Fe²⁺+H2', 'Fe+2H+=Fe+2+H2'],
      hints: ['铁是单质，盐酸中的 H⁺ 被置换。', '产物写成 Fe²⁺ 和 H₂，再配平电荷与原子。'],
      quickSolution: '铁失去 2 个电子形成 Fe²⁺，2 个 H⁺ 得到电子形成 H₂，所以 Fe + 2H⁺ = Fe²⁺ + H₂↑。',
      referenceAnswer: 'Fe + 2H⁺ = Fe²⁺ + H₂↑。'
    },
    {
      id: 'iron-q4',
      title: '滴加新制氯水后，氯气在反应中作什么剂？它把 Fe²⁺ 转化成什么？',
      answer: '氯气作氧化剂，把 Fe²⁺ 氧化为 Fe³⁺。',
      accepted: ['氧化剂Fe3+', '氧化剂Fe³⁺', '氧化剂三价铁', '氧化剂铁离子'],
      required: [['氧化剂'], ['Fe3+', 'Fe³⁺', '三价铁', 'Fe(III)', '铁离子']],
      hints: ['氯气得电子，化合价降低。', 'Fe²⁺ 失去电子后变成更高价态。'],
      quickSolution: '氯气得电子，是氧化剂；Fe²⁺ 失去电子被氧化为 Fe³⁺。',
      referenceAnswer: '氯气作氧化剂，将 Fe²⁺ 氧化为 Fe³⁺。'
    }
  ]
}

export const linkedFillDemo = {
  id: 'chem-linked-iron-001',
  subject: '化学',
  title: '铁与盐酸反应关联填空',
  concept: '金属与酸反应的连续推理',
  material: '向试管中加入少量铁粉，再加入足量稀盐酸，观察到有气泡产生，反应后溶液呈浅绿色。请根据前后因果关系完成填空。',
  blanks: [
    {
      id: 'blank-gas',
      label: '第 1 空：产生的气体是',
      answer: '氢气',
      accepted: ['氢气', 'H2', 'H₂'],
      hints: ['金属置换出了酸中的氢元素。'],
      quickSolution: '铁与稀盐酸反应会生成氢气。',
      referenceAnswer: '氢气（H₂）。',
      relation: '这一空确定反应的气体产物，也是写完整方程式的基础。'
    },
    {
      id: 'blank-valence',
      label: '第 2 空：浅绿色溶液中铁元素的化合价为',
      answer: '+2 价',
      accepted: ['+2', '2+', '正2', '+2价', '正二价', '二价'],
      hints: ['浅绿色对应亚铁离子。'],
      quickSolution: '浅绿色溶液中含有 Fe²⁺，所以铁元素为 +2 价。',
      referenceAnswer: '+2 价。',
      relation: '这一空决定下一空生成的是亚铁盐，而不是铁盐。'
    },
    {
      id: 'blank-salt',
      label: '第 3 空：反应后溶液中的主要溶质是',
      answer: '氯化亚铁',
      accepted: ['氯化亚铁', 'FeCl2', 'FeCl₂'],
      hints: ['结合第 2 空的 +2 价和盐酸提供的氯离子。'],
      quickSolution: 'Fe²⁺ 与 Cl⁻ 在溶液中形成氯化亚铁。',
      referenceAnswer: '氯化亚铁（FeCl₂）。',
      relation: '前两空确定产物后，就可以写出完整离子方程式。'
    },
    {
      id: 'blank-equation',
      label: '第 4 空：该反应的离子方程式为',
      answer: 'Fe + 2H⁺ = Fe²⁺ + H₂↑',
      accepted: ['Fe+2H+=Fe2++H2', 'Fe+2H⁺=Fe²⁺+H2', 'Fe+2H+=Fe+2+H2'],
      hints: ['把第 1、3 空的产物代入，并检查原子与电荷守恒。'],
      quickSolution: '反应物是 Fe 和 H⁺，产物是 Fe²⁺ 和 H₂，配平后得到 Fe + 2H⁺ = Fe²⁺ + H₂↑。',
      referenceAnswer: 'Fe + 2H⁺ = Fe²⁺ + H₂↑。',
      relation: '这是前三空的综合应用。'
    }
  ]
}

export const experimentCompositeDemo = {
  id: 'chem-experiment-oxygen-001',
  subject: '化学',
  title: '过氧化氢制氧气实验探究',
  difficulty: '中等',
  concept: '气体制取、检验与催化剂',
  material: '取两支试管，分别加入 3 mL 5% 的过氧化氢溶液。A 试管不添加其他物质，B 试管加入少量二氧化锰。观察到 B 中迅速产生大量气泡，将带火星的木条伸入 B 中，木条复燃。请根据实验现象完成下列探究。',
  questions: [
    {
      id: 'oxygen-q1',
      title: 'B 中产生的气体是什么？依据是什么实验现象？',
      answer: '氧气，带火星的木条复燃。',
      accepted: ['氧气带火星的木条复燃', '氧气木条复燃'],
      required: [['氧气', 'O2', 'O₂'], ['带火星', '复燃']],
      hints: ['回忆能使带火星木条复燃的气体。', '气体名称和检验现象都要写完整。'],
      quickSolution: '氧气具有助燃性，能使带火星的木条复燃，因此该气体是氧气。',
      referenceAnswer: '气体是氧气（O₂），依据是带火星的木条复燃。'
    },
    {
      id: 'oxygen-q2',
      title: '二氧化锰在该反应中起什么作用？',
      answer: '催化作用，二氧化锰是催化剂。',
      accepted: ['催化作用', '催化剂', '催化'],
      hints: ['它加快了反应速率，但本身不是主要反应物。'],
      quickSolution: '加入二氧化锰后气泡迅速增多，说明它加快过氧化氢分解，起催化作用。',
      referenceAnswer: '二氧化锰作催化剂，在反应中起催化作用。'
    },
    {
      id: 'oxygen-q3',
      title: '写出该反应的文字表达式（用“→”表示反应方向）。',
      answer: '过氧化氢 → 水 + 氧气（二氧化锰写在箭头上方）。',
      accepted: ['过氧化氢→水+氧气', '过氧化氢-二氧化锰→水+氧气', '过氧化氢=水+氧气'],
      hints: ['反应物只有过氧化氢，生成物是水和氧气。', '二氧化锰是反应条件，不要写成主要反应物。'],
      quickSolution: '过氧化氢在二氧化锰催化下分解，生成水和氧气。',
      referenceAnswer: '过氧化氢 —二氧化锰→ 水 + 氧气。'
    },
    {
      id: 'oxygen-q4',
      title: '反应前后，二氧化锰的质量和化学性质是否改变？',
      answer: '质量和化学性质都不变。',
      accepted: ['质量和化学性质都不变', '质量与化学性质均不变', '质量不变化学性质不变', '质量和化学性质不变', '质量化学性质均不改变'],
      hints: ['回忆催化剂“一变两不变”的特征。', '改变的是反应速率，不变的是自身质量与化学性质。'],
      quickSolution: '催化剂能改变反应速率，但反应前后自身质量和化学性质不变。',
      referenceAnswer: '反应前后，二氧化锰的质量和化学性质都不变。'
    }
  ]
}

export const compositeDemos = [compositeDemo, experimentCompositeDemo]

export const quickQuestions = [
  {
    id: 'quick-chem-001',
    subject: '化学',
    title: '铁与足量稀盐酸反应，产生的气体是什么？',
    material: '快速判断，不需要写过程。',
    answer: '氢气',
    accepted: ['氢气', 'H2', 'H₂'],
    hints: ['活泼金属与稀盐酸反应通常会放出一种可燃气体。'],
    quickSolution: '铁置换盐酸中的氢元素，生成氢气。',
    referenceAnswer: '氢气（H₂）。'
  },
  {
    id: 'quick-physics-001',
    subject: '物理',
    title: '质量为 2 kg 的物体受到 4 N 的合力，加速度大小是多少？',
    material: '直接使用牛顿第二定律。',
    answer: '2 m/s²',
    accepted: ['2', '2m/s2', '2m/s²', '2米每二次方秒'],
    hints: ['使用 a = F ÷ m。'],
    quickSolution: 'a = F/m = 4 N ÷ 2 kg = 2 m/s²。',
    referenceAnswer: '加速度为 2 m/s²。'
  },
  {
    id: 'quick-math-001',
    subject: '数学',
    title: '函数 f(x) = x² - 2x 的单调递增区间是什么？',
    material: '可以通过配方或求导快速判断。',
    answer: '[1, +∞)',
    accepted: ['[1,+∞)', '(1,+∞)', '[1,正无穷)', 'x≥1', 'x>1'],
    hints: ['抛物线开口向上，对称轴右侧单调递增。'],
    quickSolution: 'f(x) = (x - 1)² - 1，对称轴是 x = 1，开口向上，所以递增区间为 [1, +∞)。',
    referenceAnswer: '单调递增区间为 [1, +∞)。'
  }
]

export function normalizeAnswer(value) {
  return String(value ?? '')
    .replaceAll(' ', '')
    .replaceAll('　', '')
    .replaceAll('（', '(')
    .replaceAll('）', ')')
    .replaceAll('，', ',')
    .replaceAll('。', '')
    .replaceAll('；', ';')
    .replaceAll('↑', '')
    .replaceAll('↓', '')
    .replaceAll('＋', '+')
    .replaceAll('－', '-')
    .replaceAll('＝', '=')
    .toLowerCase()
}

export function isAnswerCorrect(input, accepted, required = []) {
  const user = normalizeAnswer(input)
  if (!user) return false
  if (required.length) {
    // 多要素答案必须同时覆盖每一组关键信息，避免只答“氧化剂”也被判为完整正确。
    return required.every(group => {
      const choices = Array.isArray(group) ? group : [group]
      return choices.some(keyword => user.includes(normalizeAnswer(keyword)))
    })
  }
  return accepted.some(item => {
    const expected = normalizeAnswer(item)
    return user === expected || (expected.length >= 2 && user.includes(expected))
  })
}
