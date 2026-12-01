import { Router } from 'express';

export const discoverRouter = Router();

const SERVER_BOOT_MS = Date.now();

export const CURATED_EVENTS = [
  {
    id: "disc-001",
    title: "Smart India Hackathon 2026",
    organizer: "Ministry of Education & AICTE",
    category: "hackathon",
    registrationDeadlineIso: new Date(Date.now() + 10 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 25 * 24 * 3600 * 1000).toISOString(),
    venue: "Nationwide Nodal Centers & Online",
    applyUrl: "https://www.sih.gov.in",
    tags: ["AI/ML", "Web Dev", "Cloud", "National"],
    description: "World's biggest open innovation hackathon for students addressing real-world problem statements.",
    source: "curated"
  },
  {
    id: "disc-002",
    title: "Google Summer of Code 2027",
    organizer: "Google Open Source",
    category: "hackathon",
    registrationDeadlineIso: new Date(Date.now() + 18 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 45 * 24 * 3600 * 1000).toISOString(),
    venue: "Remote / Online",
    applyUrl: "https://summerofcode.withgoogle.com",
    tags: ["Open Source", "Python", "Mobile", "Web Dev"],
    description: "Global stipend program introducing post-secondary students into open-source software development.",
    source: "curated"
  },
  {
    id: "disc-003",
    title: "ICPC Asia West Regional Contest 2026",
    organizer: "International Collegiate Programming Contest",
    category: "contest",
    registrationDeadlineIso: new Date(Date.now() + 8 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 15 * 24 * 3600 * 1000).toISOString(),
    venue: "IIT Kanpur Campus",
    applyUrl: "https://icpc.global",
    tags: ["Competitive Programming", "C++", "Algorithms"],
    description: "The premier global collegiate algorithmic programming competition for top university teams.",
    source: "curated"
  },
  {
    id: "disc-004",
    title: "MLH Global Hack Week 2026",
    organizer: "Major League Hacking",
    category: "hackathon",
    registrationDeadlineIso: new Date(Date.now() + 4 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 6 * 24 * 3600 * 1000).toISOString(),
    venue: "Discord / Online",
    applyUrl: "https://globalhackweek.mlh.io",
    tags: ["Web Dev", "AI/ML", "Design", "Beginner Friendly"],
    description: "Week-long beginner-friendly hacker festival featuring mini-hacks, talks, and swag giveaways.",
    source: "curated"
  },
  {
    id: "disc-005",
    title: "AWS Cloud & GenAI Hands-on Workshop",
    organizer: "Amazon Web Services Student Community",
    category: "workshop",
    registrationDeadlineIso: new Date(Date.now() + 3 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 5 * 24 * 3600 * 1000).toISOString(),
    venue: "Online via AWS Chime",
    applyUrl: "https://aws.amazon.com/developer/community/students",
    tags: ["Cloud", "AI/ML", "DevOps"],
    description: "Build, deploy, and scale Bedrock-powered generative AI apps with free AWS cloud credits.",
    source: "curated"
  },
  {
    id: "disc-006",
    title: "Codeforces Round #980 (Div. 2)",
    organizer: "Codeforces",
    category: "contest",
    registrationDeadlineIso: new Date(Date.now() + 2 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 2 * 24 * 3600 * 1000 + 3600000).toISOString(),
    venue: "Codeforces Online Platform",
    applyUrl: "https://codeforces.com/contests",
    tags: ["Competitive Programming", "Algorithms", "Math"],
    description: "Rated 2-hour algorithmic competition for division 2 coders worldwide.",
    source: "curated"
  },
  {
    id: "disc-007",
    title: "Microsoft Imagine Cup 2027",
    organizer: "Microsoft",
    category: "hackathon",
    registrationDeadlineIso: new Date(Date.now() + 20 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 60 * 24 * 3600 * 1000).toISOString(),
    venue: "Microsoft Reactor & Online",
    applyUrl: "https://imaginecup.microsoft.com",
    tags: ["AI/ML", "Cloud", "Sustainability", "Startup"],
    description: "Global student tech startup challenge with $100K grand prize and mentorship from Satya Nadella.",
    source: "curated"
  },
  {
    id: "disc-008",
    title: "ETHIndia 2026 Web3 Hackathon",
    organizer: "Devfolio & ETHGlobal",
    category: "hackathon",
    registrationDeadlineIso: new Date(Date.now() + 12 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 30 * 24 * 3600 * 1000).toISOString(),
    venue: "KTPO, Bengaluru",
    applyUrl: "https://ethindia.co",
    tags: ["Web3", "Blockchain", "Web Dev"],
    description: "Asia's largest Ethereum hackathon bringing together 2,000+ top developers and blockchain researchers.",
    source: "curated"
  },
  {
    id: "disc-009",
    title: "Atlassian University Internship & Placement Drive",
    organizer: "Atlassian Campus Hiring",
    category: "placement",
    registrationDeadlineIso: new Date(Date.now() + 6 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 14 * 24 * 3600 * 1000).toISOString(),
    venue: "Online Assessment (HackerRank)",
    applyUrl: "https://www.atlassian.com/company/careers/students",
    tags: ["Placement", "Java", "Cloud", "Distributed Systems"],
    description: "Software Engineer Intern & Graduate roles with competitive remuneration and hybrid work.",
    source: "curated"
  },
  {
    id: "disc-010",
    title: "NVIDIA Deep Learning Institute (DLI) Workshop",
    organizer: "NVIDIA DLI University Ambassador",
    category: "workshop",
    registrationDeadlineIso: new Date(Date.now() + 5 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 9 * 24 * 3600 * 1000).toISOString(),
    venue: "Virtual Lab via GPU Cloud",
    applyUrl: "https://www.nvidia.com/en-us/training",
    tags: ["AI/ML", "Python", "GPU", "Certification"],
    description: "Hands-on fundamentals of deep learning with free GPU cloud access and NVIDIA certificate.",
    source: "curated"
  },
  {
    id: "disc-011",
    title: "CyberDefenders National CTF 2026",
    organizer: "Nullcon Cybersecurity Community",
    category: "contest",
    registrationDeadlineIso: new Date(Date.now() + 7 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 11 * 24 * 3600 * 1000).toISOString(),
    venue: "Online CTF Platform",
    applyUrl: "https://cyberdefenders.org",
    tags: ["Cybersecurity", "Reverse Engineering", "Web Security"],
    description: "24-hour jeopardy-style capture the flag contest testing web security, cryptography, and forensics.",
    source: "curated"
  },
  {
    id: "disc-012",
    title: "Google Solution Challenge 2027",
    organizer: "Google Developer Student Clubs",
    category: "hackathon",
    registrationDeadlineIso: new Date(Date.now() + 22 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 50 * 24 * 3600 * 1000).toISOString(),
    venue: "Online Submission",
    applyUrl: "https://developers.google.com/community/gdsc-solution-challenge",
    tags: ["Mobile", "Flutter", "AI/ML", "Cloud"],
    description: "Build a solution using Google technologies for one or more of the United Nations 17 Sustainable Development Goals.",
    source: "curated"
  },
  {
    id: "disc-013",
    title: "LeetCode Biweekly Coding Championship",
    organizer: "LeetCode Contest Team",
    category: "contest",
    registrationDeadlineIso: new Date(Date.now() + 3 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 3 * 24 * 3600 * 1000 + 7200000).toISOString(),
    venue: "LeetCode Online",
    applyUrl: "https://leetcode.com/contest",
    tags: ["Competitive Programming", "Data Structures"],
    description: "90-minute competitive coding contest with 4 algorithmic problems ranging from easy to hard.",
    source: "curated"
  },
  {
    id: "disc-014",
    title: "Goldman Sachs Engineering Campus Hiring 2027",
    organizer: "Goldman Sachs University Relations",
    category: "placement",
    registrationDeadlineIso: new Date(Date.now() + 9 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 18 * 24 * 3600 * 1000).toISOString(),
    venue: "Online Aptitude & Tech Round",
    applyUrl: "https://www.goldmansachs.com/careers/students",
    tags: ["Placement", "FinTech", "C++", "Java"],
    description: "Pre-placement offers and summer engineering analyst opportunities for pre-final and final year students.",
    source: "curated"
  },
  {
    id: "disc-015",
    title: "TechCrunch Global Student Career Fair 2027",
    organizer: "TechCrunch Talent Network",
    category: "career_fair",
    registrationDeadlineIso: new Date(Date.now() + 15 * 24 * 3600 * 1000).toISOString(),
    eventStartIso: new Date(Date.now() + 28 * 24 * 3600 * 1000).toISOString(),
    venue: "Virtual Booths & Hopin",
    applyUrl: "https://techcrunch.com/events",
    tags: ["Startup", "Open Source", "Design", "Product"],
    description: "Virtual hiring fair connecting university talent directly with 100+ high-growth tech startups.",
    source: "curated"
  }
];

discoverRouter.get('/', (req, res) => {
  const { tags, category, page = 1, limit = 20 } = req.query;

  // Shift curated deadlines forward by elapsed uptime so long-running Render instances never serve stale dates
  const driftMs = Math.max(0, Date.now() - SERVER_BOOT_MS);
  let results = CURATED_EVENTS.map(event => ({
    ...event,
    registrationDeadlineIso: new Date(Date.parse(event.registrationDeadlineIso) + driftMs).toISOString(),
    eventStartIso: event.eventStartIso
      ? new Date(Date.parse(event.eventStartIso) + driftMs).toISOString()
      : null
  }));

  const normalizedCategory = typeof category === 'string' ? category.trim().toLowerCase() : '';
  if (normalizedCategory && normalizedCategory !== 'all') {
    results = results.filter(e => e.category.toLowerCase() === normalizedCategory);
  }

  // Interest-tag ranking: guard repeated ?tags=a&tags=b array parameters safely
  const rawTags = Array.isArray(tags) ? tags.join(',') : (typeof tags === 'string' ? tags : '');
  if (rawTags.trim().length > 0) {
    const userTags = rawTags.split(',').map(t => t.trim().toLowerCase()).filter(Boolean);
    results.sort((a, b) => {
      const matchA = a.tags.filter(t => userTags.includes(t.toLowerCase())).length;
      const matchB = b.tags.filter(t => userTags.includes(t.toLowerCase())).length;
      return matchB - matchA;
    });
  }

  const pageNum = Math.max(1, parseInt(page, 10) || 1);
  const limitNum = Math.min(50, Math.max(1, parseInt(limit, 10) || 20));
  const start = (pageNum - 1) * limitNum;
  const paginated = results.slice(start, start + limitNum);

  res.json({
    success: true,
    events: paginated
  });
});
